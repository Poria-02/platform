package cn.poria.common.security.service;

import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.constant.PlatLoginType;
import cn.poria.common.security.util.AdminPasswordPolicy;
import cn.poria.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

import static cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService.buildKey;
import static cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService.publicClientId;
import static cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService.readValues;
import static cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService.registrationId;

/** 登录时建立授权版本快照。令牌和会话校验只读取版本，变更随业务事务提交或回滚。 */
@Slf4j
@RequiredArgsConstructor
public class PlatAuthorizationVersionService {

    private static final String ADMIN_PASSWORD_VERSION = "admin_password_version";
    private static final String ADMIN_FREEZE_VERSION = "admin_freeze_version";
    private static final String ADMIN_USER_VERSION = "admin_user_version";
    private static final String ROLE_PERMISSION_VERSION = "role_permission_version";
    private static final String CLIENT_VERSION = "client_version";
    private static final String PASSWORD_POLICY = "token::admin_password_policy";
    private static final String PENDING_PREFIX = "pending:";
    private static final String FROZEN_PREFIX = "frozen:";

    private final StringRedisTemplate stringRedisTemplate;
    private final RedissonClient redissonClient;

    /** 三个版本均取自登录时的同一批读取，缺失项按原有写锁规则单独恢复。 */
    public record AdminVersions(String userVersion, String freezeVersion, String passwordVersion) {
    }

    public AdminVersions getAdminVersions(String userId) {
        String userKey = buildKey(ADMIN_USER_VERSION, userId);
        String freezeKey = buildKey(ADMIN_FREEZE_VERSION, userId);
        String passwordKey = buildKey(ADMIN_PASSWORD_VERSION, userId);
        Map<String, String> versions = readValues(stringRedisTemplate, List.of(userKey, freezeKey, passwordKey));
        return new AdminVersions(loginVersion(userKey, versions.get(userKey)),
                loginVersion(freezeKey, versions.get(freezeKey)),
                loginVersion(passwordKey, versions.get(passwordKey)));
    }

    /** 仅在 UPMS 确认客户端存在且注册配置有效之后读取或重建。 */
    @Nullable
    public String getClientVersion(String clientId) {
        String key = buildKey(CLIENT_VERSION, clientId);
        String version = loginVersion(key, stringRedisTemplate.opsForValue().get(key));
        return usableVersion(version) ? version : null;
    }

    public void changeClientVersion(String clientId) {
        writeVersion(buildKey(CLIENT_VERSION, clientId), UUID.randomUUID().toString());
    }

    private String clientKey(String registrationId) {
        return buildKey(CLIENT_VERSION, publicClientId(registrationId));
    }

    private boolean currentClient(String registeredId, String version) {
        return usableVersion(version) && registeredId.equals(registrationId(publicClientId(registeredId), version));
    }

    void checkClient(String registrationId) {
        if (!currentClient(registrationId, stringRedisTemplate.opsForValue().get(clientKey(registrationId)))) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
        }
    }

    /** 每个角色只存一个版本，修改授权时无需扫描全部用户和令牌。 */
    public Map<String, String> getRolePermissionVersions(Collection<Long> roleIds) {
        List<String> ids = roleIds.stream().map(String::valueOf).distinct().toList();
        List<String> keys = ids.stream().map(id -> buildKey(ROLE_PERMISSION_VERSION, id)).toList();
        Map<String, String> versions = readValues(stringRedisTemplate, keys);
        Map<String, String> snapshot = new HashMap<>();
        for (String id : ids) {
            String key = buildKey(ROLE_PERMISSION_VERSION, id);
            snapshot.put(id, loginVersion(key, versions.get(key)));
        }
        return snapshot;
    }

    public void changeRolePermissions(Collection<Long> roleIds) {
        roleIds.stream().distinct().sorted().forEach(id ->
                writeVersion(buildKey(ROLE_PERMISSION_VERSION, id.toString()), UUID.randomUUID().toString()));
    }

    /** 改密后轮换账号的密码版本。每次都生成独立随机值，不把密码散列作为会话凭据。 */
    public void changeAdminPassword(String userId) {
        Assert.hasText(userId, "userId cannot be empty");
        writeVersion(buildKey(ADMIN_PASSWORD_VERSION, userId), UUID.randomUUID().toString());
    }

    /** 身份变更时先撤销原版本，设备会话由会话管理器在事务提交后清理。 */
    void changeAdminIdentity(String userId) {
        Assert.hasText(userId, "userId cannot be empty");
        writeVersion(buildKey(ADMIN_USER_VERSION, userId), UUID.randomUUID().toString());
    }

    public void changeAdminFreezeState(String userId, boolean frozen) {
        String version = (frozen ? FROZEN_PREFIX : "") + UUID.randomUUID();
        writeVersion(buildKey(ADMIN_FREEZE_VERSION, userId), version);
    }

    /**
     * 登录时校对数据库中的密码有效期。普通请求只读取 Redis 里的策略。
     * 发现差异后，持有与参数写事务相同的锁再读一次数据库，避免旧查询结果覆盖新策略。
     */
    @Nullable
    public AdminPasswordPolicy getAdminPasswordPolicy(IntSupplier validDays) {
        String value = stringRedisTemplate.opsForValue().get(PASSWORD_POLICY);
        if (usableVersion(value)) {
            AdminPasswordPolicy current = AdminPasswordPolicy.decode(value);
            if (current.days() == readPasswordDays(validDays)) {
                return current;
            }
        }

        RLock lock = redissonClient.getLock(PASSWORD_POLICY + "::lock");
        if (lock.isHeldByCurrentThread() || !lock.tryLock()) {
            return null;
        }
        try {
            String latest = stringRedisTemplate.opsForValue().get(PASSWORD_POLICY);
            int days = readPasswordDays(validDays);
            if (days <= 0) {
                // 直接删除、停用或写入非法值时不能继续按原策略放行。
                if (latest != null) {
                    stringRedisTemplate.delete(PASSWORD_POLICY);
                    log.warn("管理台密码有效期未配置、已停用或值无效，已停用原策略");
                }
                return null;
            }
            AdminPasswordPolicy policy = usableVersion(latest) ? AdminPasswordPolicy.decode(latest) : null;
            if (policy != null && policy.days() == days) {
                return policy;
            }
            AdminPasswordPolicy updated = policy == null ? AdminPasswordPolicy.initial(days)
                    : policy.change(days, System.currentTimeMillis());
            stringRedisTemplate.opsForValue().set(PASSWORD_POLICY, updated.encode());
            return updated;
        } finally {
            lock.unlock();
        }
    }

    private int readPasswordDays(IntSupplier validDays) {
        try {
            return validDays.getAsInt();
        } catch (ServiceException invalidSetting) {
            // 配置不合法与数据库暂时不可用分开处理，连接异常交由调用方重试。
            return 0;
        }
    }

    public void changeAdminPasswordPolicy(int days) {
        writeVersion(PASSWORD_POLICY, current -> {
            AdminPasswordPolicy policy = usableVersion(current)
                    ? AdminPasswordPolicy.decode(current).change(days, System.currentTimeMillis())
                    : AdminPasswordPolicy.initial(days);
            return policy.encode();
        });
    }

    /** 单条授权和批量查询都一次读取相关客户端、账号和角色的当前版本。 */
    Map<String, String> readAuthorizationVersions(Collection<OAuth2Authorization> authorizations) {
        Set<String> keys = new LinkedHashSet<>();
        for (OAuth2Authorization authorization : authorizations) {
            keys.add(clientKey(authorization.getRegisteredClientId()));
            collectVersionKeys(SecurityUtils.getLoginUser(authorization), keys);
        }
        return readValues(stringRedisTemplate, keys);
    }

    boolean matches(String registrationId, @Nullable PlatUser user, Map<String, String> versions) {
        if (!currentClient(registrationId, versions.get(clientKey(registrationId)))) {
            return false;
        }
        return user == null
                || !PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())
                || matchesVersions(user, versions);
    }

    boolean isCurrentUser(PlatUser user) {
        if (!PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())) {
            return true;
        }
        Set<String> keys = new LinkedHashSet<>();
        collectVersionKeys(user, keys);
        return matchesVersions(user, readValues(stringRedisTemplate, keys));
    }

    private void collectVersionKeys(PlatUser user, Set<String> keys) {
        if (user == null || !PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())) {
            return;
        }
        keys.add(PASSWORD_POLICY);
        keys.add(buildKey(ADMIN_PASSWORD_VERSION, user.getId()));
        keys.add(buildKey(ADMIN_FREEZE_VERSION, user.getId()));
        keys.add(buildKey(ADMIN_USER_VERSION, user.getId()));
        if (user.getRoles() != null) {
            user.getRoles().forEach(role -> keys.add(buildKey(ROLE_PERMISSION_VERSION, role)));
        }
    }

    /** 普通请求、授权码兑换、刷新、静默续期和在线列表复用同一判定。旧版本会话缺少快照，需要重新登录。 */
    private boolean matchesVersions(PlatUser user, Map<String, String> versions) {
        if (user.getRoles() == null || user.getPermissionVersions() == null
                || !user.getRoles().equals(user.getPermissionVersions().keySet())) {
            return false;
        }

        String policyValue = versions.get(PASSWORD_POLICY);
        if (!usableVersion(policyValue)) {
            return false;
        }
        AdminPasswordPolicy policy = AdminPasswordPolicy.decode(policyValue);
        if (!policy.valid(user.getPasswordPolicyVersion(), user.getPasswordChangedAt(),
                user.getPasswordExpiresAt(), System.currentTimeMillis())) {
            return false;
        }

        String password = versions.get(buildKey(ADMIN_PASSWORD_VERSION, user.getId()));
        if (!usableVersion(password) || !password.equals(user.getPasswordVersion())) {
            return false;
        }
        String freeze = versions.get(buildKey(ADMIN_FREEZE_VERSION, user.getId()));
        if (!usableVersion(freeze) || freeze.startsWith(FROZEN_PREFIX) || !freeze.equals(user.getFreezeVersion())) {
            return false;
        }
        String identity = versions.get(buildKey(ADMIN_USER_VERSION, user.getId()));
        if (!usableVersion(identity) || !identity.equals(user.getUserVersion())) {
            return false;
        }

        for (String role : user.getRoles()) {
            String value = versions.get(buildKey(ROLE_PERMISSION_VERSION, role));
            if (!usableVersion(value) || !value.equals(user.getPermissionVersions().get(role))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 仅供 UPMS 构建登录快照。版本丢失或上次事务未完成发布时，取得写锁后再生成新版本。
     * 账号和菜单必须在此之后重新从数据库读取。令牌校验和静默续期只读，不能恢复版本。
     */
    private String loginVersion(String key, String value) {
        if (usableVersion(value)) {
            return value;
        }
        RLock lock = redissonClient.getLock(key + "::lock");
        // 首次并发登录时等待其他请求初始化版本，再在锁内复查。遇到待提交的版本不等待。
        int waitMillis = value == null ? 500 : 0;
        try {
            if (lock.isHeldByCurrentThread() || !lock.tryLock(waitMillis, TimeUnit.MILLISECONDS)) {
                return PENDING_PREFIX;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PENDING_PREFIX;
        }
        try {
            String current = stringRedisTemplate.opsForValue().get(key);
            if (usableVersion(current)) {
                return current;
            }
            String version = UUID.randomUUID().toString();
            stringRedisTemplate.opsForValue().set(key, version);
            return version;
        } finally {
            lock.unlock();
        }
    }

    private boolean usableVersion(String version) {
        return version != null && !version.isBlank() && !version.startsWith(PENDING_PREFIX);
    }

    /** 写锁持有至事务结束。同一事务反复修改同一版本时，保留最初快照，只发布最后一次修改。 */
    private void writeVersion(String key, String version) {
        writeVersion(key, previous -> version);
    }

    private void writeVersion(String key, UnaryOperator<String> update) {
        boolean transactional = TransactionSynchronizationManager.isSynchronizationActive();
        if (transactional) {
            for (TransactionSynchronization synchronization : TransactionSynchronizationManager.getSynchronizations()) {
                if (synchronization instanceof VersionChange change && change.key.equals(key)) {
                    change.version = update.apply(change.version);
                    return;
                }
            }
        }
        RLock lock = redissonClient.getLock(key + "::lock");
        if (lock.isHeldByCurrentThread() || !lock.tryLock()) {
            throw new IllegalStateException("授权配置正在调整，请稍后重试");
        }
        boolean deferred = false;
        try {
            String previous = stringRedisTemplate.opsForValue().get(key);
            String version = update.apply(previous);
            if (!transactional) {
                stringRedisTemplate.opsForValue().set(key, version);
                return;
            }
            VersionChange change = new VersionChange(key, previous, version, lock);
            TransactionSynchronizationManager.registerSynchronization(change);
            deferred = true;
            stringRedisTemplate.opsForValue().set(key, change.pending);
        } finally {
            if (!deferred) {
                lock.unlock();
            }
        }
    }

    /** 事务提交后发布新版本，回滚恢复原值。异常时保留待处理标记，旧凭据失效，后续登录重新读取数据库。 */
    private final class VersionChange implements TransactionSynchronization {

        private final String key;
        private final String previous;
        private final String pending = PENDING_PREFIX + UUID.randomUUID();
        private final RLock lock;
        private String version;

        private VersionChange(String key, String previous, String version, RLock lock) {
            this.key = key;
            this.version = version;
            this.lock = lock;
            this.previous = previous;
        }

        @Override
        public void afterCompletion(int status) {
            try {
                if (!pending.equals(stringRedisTemplate.opsForValue().get(key))) {
                    return;
                }
                if (status == STATUS_COMMITTED) {
                    stringRedisTemplate.opsForValue().set(key, version);
                } else if (status == STATUS_ROLLED_BACK) {
                    if (previous == null) {
                        stringRedisTemplate.delete(key);
                    } else {
                        stringRedisTemplate.opsForValue().set(key, previous);
                    }
                }
            } catch (RuntimeException ex) {
                log.error("授权版本发布失败，待下次认证时重建", ex);
            } finally {
                lock.unlock();
            }
        }
    }
}
