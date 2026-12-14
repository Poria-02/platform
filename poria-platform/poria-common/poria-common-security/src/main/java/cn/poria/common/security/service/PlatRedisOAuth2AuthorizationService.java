package cn.poria.common.security.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.constant.PlatLoginType;
import cn.poria.common.security.util.AdminPasswordPolicy;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2DeviceCode;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.core.OAuth2UserCode;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;

import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.UnaryOperator;

/**
 * 在 Redis 保存完整 OAuth2 授权和短期令牌索引。登录会话独立于单次授权，
 * 同一浏览器的不同应用可共用登录状态，退出和账号状态变更对所有相关令牌生效。
 */
@Slf4j
public class PlatRedisOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private static final String AUTHORIZATION = "token";

    private static final String ADMIN_PASSWORD_VERSION = "admin_password_version";

    private static final String ADMIN_FREEZE_VERSION = "admin_freeze_version";
    private static final String ADMIN_USER_VERSION = "admin_user_version";
    private static final String ROLE_PERMISSION_VERSION = "role_permission_version";
    private static final String CLIENT_VERSION = "client_version";
    private static final String PASSWORD_POLICY = "token::admin_password_policy";
    private static final String PENDING_PREFIX = "pending:";
    private static final String FROZEN_PREFIX = "frozen:";

    private static final String REVISION = PlatRedisOAuth2AuthorizationService.class.getName() + ".revision";
    private static final String ID = "id";

    private static final Map<String, Class<? extends OAuth2Token>> TOKEN_TYPES = Map.of(
            OAuth2ParameterNames.CODE, OAuth2AuthorizationCode.class,
            OAuth2ParameterNames.ACCESS_TOKEN, OAuth2AccessToken.class,
            OAuth2ParameterNames.REFRESH_TOKEN, OAuth2RefreshToken.class,
            OAuth2ParameterNames.DEVICE_CODE, OAuth2DeviceCode.class,
            OAuth2ParameterNames.USER_CODE, OAuth2UserCode.class,
            OidcParameterNames.ID_TOKEN, OidcIdToken.class);

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final RedissonClient redissonClient;
    private final PlatSessionRegistry sessions;

    public PlatRedisOAuth2AuthorizationService(RedisTemplate<String, Object> redisTemplate,
                                              StringRedisTemplate stringRedisTemplate,
                                              RedissonClient redissonClient) {
        this.redisTemplate = redisTemplate;
        this.stringRedisTemplate = stringRedisTemplate;
        this.redissonClient = redissonClient;
        this.sessions = new PlatSessionRegistry(redisTemplate, redissonClient, this::isCurrentUser);
    }

    /** SAS 内部注册 ID 携带配置版本。OAuth 协议和管理台仍只使用公开的 client_id。 */
    public static String registrationId(String clientId, String version) {
        Assert.hasText(clientId, "clientId cannot be empty");
        Assert.hasText(version, "client version cannot be empty");
        return clientId + ":" + version;
    }

    public static String publicClientId(String registrationId) {
        int separator = registrationId.indexOf(':');
        return separator < 0 ? registrationId : registrationId.substring(0, separator);
    }

    /** 仅在 UPMS 确认客户端存在且注册配置有效之后读取或重建。 */
    @Nullable
    public String getClientVersion(String clientId) {
        String version = loginVersion(buildKey(CLIENT_VERSION, clientId));
        return usableVersion(version) ? version : null;
    }

    public void changeClientVersion(String clientId) {
        writeVersion(buildKey(CLIENT_VERSION, clientId), UUID.randomUUID().toString());
    }

    private String clientKey(String registrationId) {
        return buildKey(CLIENT_VERSION, publicClientId(registrationId));
    }

    private boolean currentClient(String registrationId, String version) {
        return usableVersion(version) && registrationId.equals(registrationId(publicClientId(registrationId), version));
    }

    private void checkClient(String registrationId) {
        if (!currentClient(registrationId, stringRedisTemplate.opsForValue().get(clientKey(registrationId)))) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
        }
    }

    /** 交互登录成功后调用一次，后续授权码换取令牌和续期都沿用登录时的设备会话。 */
    public void registerSession(PlatUser user, String clientId, String policy, int maxSessions,
                                int idleSeconds, int maxSeconds) {
        checkClient(clientId);
        sessions.bind(user, clientId, policy, maxSessions, idleSeconds, maxSeconds, true);
    }

    /** 浏览器登录同时登记仅可用于原会话退出的凭据，注册不完整时不签发授权。 */
    public void registerSession(PlatUser user, String clientId, String policy, int maxSessions,
                                int idleSeconds, int maxSeconds, String logoutProof) {
        Assert.hasText(logoutProof, "logout proof cannot be empty");
        registerSession(user, clientId, policy, maxSessions, idleSeconds, maxSeconds);
        try {
            sessions.rememberLogout(user, logoutProof, maxSeconds);
        } catch (RuntimeException ex) {
            sessions.revoke(user);
            throw ex;
        }
    }

    /** 仅在重试有可靠的退出凭据，或服务端已确认原会话失效时返回成功。 */
    public boolean retryLogout(String sessionId, String logoutProof) {
        if (sessionId == null || sessionId.length() != 36) {
            return false;
        }
        return sessions.retryLogout(sessionId, logoutProof);
    }

    /** 认证中心确认双方允许单点登录后，将目标客户端加入同一浏览器会话。 */
    public void bindClient(PlatUser user, String clientId, String policy, int maxSessions,
                           int idleSeconds, int maxSeconds) {
        checkClient(clientId);
        sessions.bind(user, clientId, policy, maxSessions, idleSeconds, maxSeconds, false);
    }

    public boolean isSessionActive(PlatUser user) {
        return user != null && user.getSessionId() != null && isCurrentUser(user) && sessions.active(user, null);
    }

    /** 仅由实际用户活动更新空闲计时，后台续期和令牌内省不会延长会话。 */
    public void touchSession(PlatUser user) {
        if (user != null && user.getSessionId() != null) {
            sessions.touch(user);
        }
    }

    public void revokeSession(PlatUser user) {
        if (user != null && user.getSessionId() != null) {
            sessions.revoke(user);
        }
    }

    /** 改密后轮换账号的密码版本。每次都生成独立随机值，不把密码散列作为会话凭据。 */
    public void revokeAdminSessions(String userId) {
        Assert.hasText(userId, "userId cannot be empty");
        writeVersion(buildKey(ADMIN_PASSWORD_VERSION, userId), UUID.randomUUID().toString());
    }

    public String getAdminPasswordVersion(String userId) {
        return loginVersion(buildKey(ADMIN_PASSWORD_VERSION, userId));
    }

    public String getAdminFreezeVersion(String userId) {
        return loginVersion(buildKey(ADMIN_FREEZE_VERSION, userId));
    }

    /** 读取账号基本信息前取版本，避免登录途中把旧部门或旧角色绑定到刚变更的版本。 */
    public String getAdminUserVersion(String userId) {
        return loginVersion(buildKey(ADMIN_USER_VERSION, userId));
    }

    private String loginVersion(String key) {
        return loginVersion(key, stringRedisTemplate.opsForValue().get(key));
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
        if (lock.isHeldByCurrentThread() || !lock.tryLock()) {
            // 写事务尚未结束，不能把事务中间状态当作已提交状态签发会话。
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

    /**
     * 登录和 UPMS 定时校对使用数据库中的当前天数。普通请求只读取 Redis 里的策略。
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

    /** 每个角色只存一个版本，修改授权时无需扫描全部用户和令牌。 */
    public Map<String, String> getRolePermissionVersions(Collection<Long> roleIds) {
        List<String> ids = roleIds.stream().map(String::valueOf).distinct().toList();
        Map<String, String> versions = readVersions(ids.stream().map(id -> buildKey(ROLE_PERMISSION_VERSION, id)).toList());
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

    /** 删除、调部门或调整角色时撤销此账号全部设备会话，版本还会拦截变更前发起的并发登录。 */
    public void changeAdminIdentity(String userId) {
        Assert.hasText(userId, "userId cannot be empty");
        writeVersion(buildKey(ADMIN_USER_VERSION, userId), UUID.randomUUID().toString());
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        sessions.revokeAdmin(userId);
                    } catch (RuntimeException ex) {
                        // 已提交的身份变更由版本校验兜底，旧设备记录保留至自然过期。
                        log.warn("账号变更已提交，清理设备会话失败", ex);
                    }
                }
            });
        } else {
            sessions.revokeAdmin(userId);
        }
    }

    public void changeAdminFreezeState(String userId, boolean frozen) {
        String version = (frozen ? FROZEN_PREFIX : "") + UUID.randomUUID();
        writeVersion(buildKey(ADMIN_FREEZE_VERSION, userId), version);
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

    /**
     * PKCE 校验和换码提供者都需要读取授权码。成功换码时才消费授权码，用授权版本保证
     * 同时读到相同快照的请求只有一个能提交，避免并发换码或刷新覆盖已经签发的令牌。
     */
    @Override
    public void save(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        String id = authorization.getId();
        RLock lock = redissonClient.getLock(buildKey("lock", DigestUtil.sha256Hex(id)));
        lock.lock();
        try {
            OAuth2Authorization current = readById(id);
            String revision = authorization.getAttribute(REVISION);
            if (!Objects.equals(revision, current == null ? null : current.getAttribute(REVISION))
                    || isRevoked(authorization)) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
            boolean exchanging = AuthorizationGrantType.AUTHORIZATION_CODE.equals(authorization.getAuthorizationGrantType())
                    && authorization.getAccessToken() != null && (current == null || current.getAccessToken() == null);
            if (exchanging && (current == null || code == null || !code.isInvalidated()
                    || !matches(current, OAuth2ParameterNames.CODE, code.getToken().getTokenValue()))) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }

            OAuth2Authorization saved = OAuth2Authorization.from(authorization)
                    .attribute(REVISION, UUID.randomUUID().toString()).build();
            Instant now = Instant.now();
            Map<String, Duration> indexes = activeIndexes(saved, now);
            if (indexes.isEmpty()) {
                redisTemplate.delete(buildKey(ID, id));
            } else {
                // 索引仅保存授权 ID。主记录替换前后都要校验当前令牌值，轮换时旧索引无法解析到新令牌。
                indexes.forEach((key, ttl) -> redisTemplate.opsForValue().set(key, id, ttl));
                Duration ttl = indexes.values().stream().max(Duration::compareTo).orElseThrow();
                redisTemplate.opsForValue().set(buildKey(ID, id), saved, ttl);
            }
            if (current != null) {
                Set<String> obsolete = indexKeys(current);
                obsolete.removeAll(indexes.keySet());
                if (!obsolete.isEmpty()) {
                    redisTemplate.delete(obsolete);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    private Map<String, Duration> activeIndexes(OAuth2Authorization authorization, Instant now) {
        Map<String, Duration> indexes = new HashMap<>();
        String state = authorization.getAttribute(OAuth2ParameterNames.STATE);
        if (state != null) {
            indexes.put(indexKey(OAuth2ParameterNames.STATE, state), Duration.ofMinutes(10));
        }
        TOKEN_TYPES.forEach((type, tokenClass) -> {
            OAuth2Authorization.Token<?> entry = authorization.getToken(tokenClass);
            if (entry != null && entry.isActive()) {
                OAuth2Token token = entry.getToken();
                Instant expiresAt = token.getExpiresAt();
                if (expiresAt != null && expiresAt.toEpochMilli() > now.toEpochMilli()) {
                    Duration ttl = Duration.ofMillis(expiresAt.toEpochMilli() - now.toEpochMilli());
                    indexes.put(indexKey(type, token.getTokenValue()), ttl);
                }
            }
        });
        return indexes;
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        String id = authorization.getId();
        RLock lock = redissonClient.getLock(buildKey("lock", DigestUtil.sha256Hex(id)));
        lock.lock();
        try {
            OAuth2Authorization current = readById(id);
            Set<String> keys = indexKeys(current == null ? authorization : current);
            keys.add(buildKey(ID, id));
            redisTemplate.delete(keys);
        } finally {
            lock.unlock();
        }
    }

    private Set<String> indexKeys(OAuth2Authorization authorization) {
        Set<String> keys = new HashSet<>();
        String state = authorization.getAttribute(OAuth2ParameterNames.STATE);
        if (state != null) {
            keys.add(indexKey(OAuth2ParameterNames.STATE, state));
        }
        TOKEN_TYPES.forEach((type, tokenClass) -> {
            OAuth2Authorization.Token<?> entry = authorization.getToken(tokenClass);
            if (entry != null) {
                String token = entry.getToken().getTokenValue();
                keys.add(indexKey(type, token));
            }
        });
        return keys;
    }

    @Override
    @Nullable
    public OAuth2Authorization findById(String id) {
        Assert.hasText(id, "id cannot be empty");
        OAuth2Authorization authorization = readById(id);
        return authorization == null || isRevoked(authorization) ? null : authorization;
    }

    private OAuth2Authorization readById(String id) {
        Object value = redisTemplate.opsForValue().get(buildKey(ID, id));
        return value instanceof OAuth2Authorization authorization ? authorization : null;
    }

    @Override
    @Nullable
    public OAuth2Authorization findByToken(String token, @Nullable OAuth2TokenType tokenType) {
        Assert.hasText(token, "token cannot be empty");
        List<String> types = new ArrayList<>();
        if (tokenType == null) {
            types.addAll(TOKEN_TYPES.keySet());
            types.add(OAuth2ParameterNames.STATE);
        } else if (TOKEN_TYPES.containsKey(tokenType.getValue()) || OAuth2ParameterNames.STATE.equals(tokenType.getValue())) {
            types.add(tokenType.getValue());
        } else {
            return null;
        }
        List<String> keys = types.stream().map(type -> indexKey(type, token)).toList();
        List<Object> values = redisTemplate.opsForValue().multiGet(keys);
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) instanceof String id) {
                OAuth2Authorization authorization = readById(id);
                if (authorization != null && matches(authorization, types.get(i), token) && !isRevoked(authorization)) {
                    return authorization;
                }
            }
        }
        return null;
    }

    private boolean matches(OAuth2Authorization authorization, String type, String token) {
        if (OAuth2ParameterNames.STATE.equals(type)) {
            return token.equals(authorization.getAttribute(OAuth2ParameterNames.STATE));
        }
        OAuth2Authorization.Token<?> entry = authorization.getToken(TOKEN_TYPES.get(type));
        return entry != null && entry.isActive() && token.equals(entry.getToken().getTokenValue());
    }

    private boolean isRevoked(OAuth2Authorization authorization) {
        String registration = authorization.getRegisteredClientId();
        String clientKey = clientKey(registration);
        if (AuthorizationGrantType.CLIENT_CREDENTIALS.equals(authorization.getAuthorizationGrantType())) {
            return !currentClient(registration, stringRedisTemplate.opsForValue().get(clientKey));
        }
        PlatUser user = loginUser(authorization);
        if (user == null || user.getSessionId() == null) {
            return true;
        }
        Set<String> keys = new LinkedHashSet<>();
        keys.add(clientKey);
        boolean admin = PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType());
        if (admin) {
            collectVersionKeys(user, keys);
        }
        Map<String, String> versions = readVersions(keys);
        return !currentClient(registration, versions.get(clientKey))
                || admin && !matchesVersions(user, versions)
                || !sessions.active(user, registration);
    }

    private boolean isCurrentUser(PlatUser user) {
        if (!PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())) {
            return true;
        }
        Set<String> keys = new LinkedHashSet<>();
        collectVersionKeys(user, keys);
        return matchesVersions(user, readVersions(keys));
    }

    private PlatUser loginUser(OAuth2Authorization authorization) {
        Object principal = authorization.getAttribute(Principal.class.getName());
        if (AuthorizationGrantType.AUTHORIZATION_CODE.equals(authorization.getAuthorizationGrantType())
                && principal instanceof Authentication authentication && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof PlatUser user) {
            return user;
        }
        return null;
    }

    private void collectVersionKeys(PlatUser user, Set<String> keys) {
        keys.add(PASSWORD_POLICY);
        keys.add(buildKey(ADMIN_PASSWORD_VERSION, user.getId()));
        keys.add(buildKey(ADMIN_FREEZE_VERSION, user.getId()));
        keys.add(buildKey(ADMIN_USER_VERSION, user.getId()));
        if (user.getRoles() != null) {
            user.getRoles().forEach(role -> keys.add(buildKey(ROLE_PERMISSION_VERSION, role)));
        }
    }

    private Map<String, String> readVersions(Collection<String> keys) {
        if (keys.isEmpty()) {
            return Map.of();
        }
        List<String> values = stringRedisTemplate.opsForValue().multiGet(keys);
        Assert.state(values != null && values.size() == keys.size(), "读取账号版本失败");
        Map<String, String> versions = new HashMap<>();
        int index = 0;
        for (String key : keys) {
            String version = values.get(index++);
            if (version != null) {
                versions.put(key, version);
            }
        }
        return versions;
    }

    /** 普通请求、授权码兑换、刷新、静默续期和在线列表复用同一判定。旧版本会话缺少快照，需要重新登录。 */
    private boolean matchesVersions(PlatUser user, Map<String, String> versions) {
        String policy = versions.get(PASSWORD_POLICY);
        if (!usableVersion(policy) || user.getRoles() == null || user.getPermissionVersions() == null
                || !user.getRoles().equals(user.getPermissionVersions().keySet())
                || !AdminPasswordPolicy.decode(policy).valid(user.getPasswordPolicyVersion(),
                user.getPasswordChangedAt(), user.getPasswordExpiresAt(), System.currentTimeMillis())) {
            return false;
        }
        String password = versions.get(buildKey(ADMIN_PASSWORD_VERSION, user.getId()));
        if (!usableVersion(password) || !password.equals(user.getPasswordVersion())) {
            return false;
        }
        String freeze = versions.get(buildKey(ADMIN_FREEZE_VERSION, user.getId()));
        String identity = versions.get(buildKey(ADMIN_USER_VERSION, user.getId()));
        if (!usableVersion(freeze) || freeze.startsWith(FROZEN_PREFIX) || !freeze.equals(user.getFreezeVersion())
                || !usableVersion(identity) || !identity.equals(user.getUserVersion())) {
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

    /** 批量读取访问令牌、账号版本和设备会话，避免令牌管理分页时逐条访问 Redis。 */
    public List<OAuth2Authorization> findActiveAccessTokens(List<String> accessKeys) {
        // 老版本键名含有原始令牌且值可能引用已移除的授权类，读取前即排除。
        String prefix = buildKey(OAuth2ParameterNames.ACCESS_TOKEN, "sha256:");
        List<String> activeKeys = accessKeys.stream().filter(key -> key.startsWith(prefix)).toList();
        if (activeKeys.isEmpty()) {
            return List.of();
        }
        List<Object> values = redisTemplate.opsForValue().multiGet(activeKeys);
        List<String> idKeys = new ArrayList<>();
        List<String> indexes = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) instanceof String id) {
                idKeys.add(buildKey(ID, id));
                indexes.add(activeKeys.get(i));
            }
        }
        if (idKeys.isEmpty()) {
            return List.of();
        }
        List<Object> records = redisTemplate.opsForValue().multiGet(idKeys);
        List<OAuth2Authorization> authorizations = new ArrayList<>();
        for (int i = 0; i < records.size(); i++) {
            if (records.get(i) instanceof OAuth2Authorization authorization && authorization.getAccessToken() != null
                    && authorization.getAccessToken().isActive()) {
                String token = authorization.getAccessToken().getToken().getTokenValue();
                if (indexKey(OAuth2ParameterNames.ACCESS_TOKEN, token).equals(indexes.get(i))) {
                    authorizations.add(authorization);
                }
            }
        }

        Set<String> versionKeys = new LinkedHashSet<>();
        Map<String, Integer> sessionOffsets = new HashMap<>();
        List<String> sessionKeys = new ArrayList<>();
        for (OAuth2Authorization authorization : authorizations) {
            versionKeys.add(clientKey(authorization.getRegisteredClientId()));
            PlatUser user = loginUser(authorization);
            if (user == null) {
                continue;
            }
            if (PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())) {
                collectVersionKeys(user, versionKeys);
            }
            if (user.getSessionId() != null && !sessionOffsets.containsKey(sessions.key(user))) {
                sessionOffsets.put(sessions.key(user), sessionKeys.size());
                sessionKeys.add(sessions.key(user));
            }
        }
        Map<String, String> versions = readVersions(versionKeys);
        List<Object> devices = sessionKeys.isEmpty() ? List.of() : redisTemplate.opsForValue().multiGet(sessionKeys);
        return authorizations.stream().filter(authorization -> {
            String registration = authorization.getRegisteredClientId();
            if (!currentClient(registration, versions.get(clientKey(registration)))) {
                return false;
            }
            PlatUser user = loginUser(authorization);
            if (user == null || user.getSessionId() == null) {
                return AuthorizationGrantType.CLIENT_CREDENTIALS.equals(authorization.getAuthorizationGrantType());
            }
            if (PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType()) && !matchesVersions(user, versions)) {
                return false;
            }
            return sessions.active(user, authorization.getRegisteredClientId(),
                    devices.get(sessionOffsets.get(sessions.key(user))));
        }).toList();
    }

    private String indexKey(String type, String value) {
        return buildKey(type, "sha256:" + DigestUtil.sha256Hex(value));
    }

    private String buildKey(String type, String id) {
        return String.format("%s::%s::%s", AUTHORIZATION, type, id);
    }
}
