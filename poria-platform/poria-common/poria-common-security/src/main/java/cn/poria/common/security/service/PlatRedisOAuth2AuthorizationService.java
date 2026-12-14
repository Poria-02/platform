package cn.poria.common.security.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.security.constant.PlatLoginType;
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

/**
 * 在 Redis 保存完整 OAuth2 授权和短期令牌索引。登录会话独立于单次授权，
 * 同一浏览器的不同应用可共用登录状态，退出和账号状态变更对所有相关令牌生效。
 */
public class PlatRedisOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private static final String AUTHORIZATION = "token";

    private static final String ADMIN_PASSWORD_VERSION = "admin_password_version";

    private static final String ADMIN_FREEZE_VERSION = "admin_freeze_version";
    private static final String ADMIN_USER_VERSION = "admin_user_version";
    private static final String ROLE_PERMISSION_VERSION = "role_permission_version";
    private static final String PENDING_PREFIX = "pending:";
    private static final String FROZEN_PREFIX = "frozen:";
    private static final String INITIAL_VERSION = "initial";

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

    /** 交互登录成功后调用一次，后续授权码换取令牌和续期都沿用登录时的设备会话。 */
    public void registerSession(PlatUser user, String clientId, String policy, int maxSessions,
                                int idleSeconds, int maxSeconds) {
        sessions.bind(user, clientId, policy, maxSessions, idleSeconds, maxSeconds, true);
    }

    /** 认证中心确认双方允许单点登录后，将目标客户端加入同一浏览器会话。 */
    public void bindClient(PlatUser user, String clientId, String policy, int maxSessions,
                           int idleSeconds, int maxSeconds) {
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

    /**
     * 按用户 ID 撤销全部客户端的旧密码会话。密码写入和版本更新处于同一次改密流程。
     */
    public void revokeAdminSessions(String userId, String encodedPassword) {
        Assert.hasText(userId, "userId cannot be empty");
        Assert.hasText(encodedPassword, "encodedPassword cannot be empty");
        writeVersion(buildKey(ADMIN_PASSWORD_VERSION, userId), DigestUtil.sha256Hex(encodedPassword));
    }

    public String getAdminFreezeVersion(String userId) {
        String version = stringRedisTemplate.opsForValue().get(buildKey(ADMIN_FREEZE_VERSION, userId));
        return version == null ? INITIAL_VERSION : version;
    }

    /** 读取账号基本信息前取版本，避免登录途中把旧部门或旧角色绑定到刚变更的版本。 */
    public String getAdminUserVersion(String userId) {
        String version = stringRedisTemplate.opsForValue().get(buildKey(ADMIN_USER_VERSION, userId));
        return version == null ? INITIAL_VERSION : version;
    }

    /** 每个角色只存一个版本，修改授权时无需扫描全部用户和令牌。 */
    public Map<String, String> getRolePermissionVersions(Collection<Long> roleIds) {
        List<String> ids = roleIds.stream().map(String::valueOf).distinct().toList();
        Map<String, String> versions = readVersions(ids.stream().map(id -> buildKey(ROLE_PERMISSION_VERSION, id)).toList());
        Map<String, String> snapshot = new HashMap<>();
        for (String id : ids) {
            snapshot.put(id, versions.getOrDefault(buildKey(ROLE_PERMISSION_VERSION, id), INITIAL_VERSION));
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
                    sessions.revokeAdmin(userId);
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

    /**
     * 持锁到数据库事务结束。待提交期间拒绝旧凭据，防止其他写入把中间标记当成可回滚的历史版本。
     * 同一角色被不同菜单并发修改时快速失败，由业务事务回滚后重试。
     */
    private void writeVersion(String key, String version) {
        RLock lock = redissonClient.getLock(key + "::lock");
        if (!lock.tryLock()) {
            throw new IllegalStateException("账号或角色正在调整，请稍后重试");
        }
        boolean deferred = false;
        try {
            if (!TransactionSynchronizationManager.isSynchronizationActive()) {
                stringRedisTemplate.opsForValue().set(key, version);
                return;
            }
            String previous = stringRedisTemplate.opsForValue().get(key);
            String pending = PENDING_PREFIX + UUID.randomUUID();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    try {
                        if (!pending.equals(stringRedisTemplate.opsForValue().get(key))) {
                            return;
                        }
                        if (status == STATUS_ROLLED_BACK && previous == null) {
                            stringRedisTemplate.delete(key);
                        } else {
                            stringRedisTemplate.opsForValue().set(key, status == STATUS_ROLLED_BACK ? previous : version);
                        }
                    } finally {
                        lock.unlock();
                    }
                }
            });
            deferred = true;
            stringRedisTemplate.opsForValue().set(key, pending);
        } finally {
            if (!deferred) {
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
        if (AuthorizationGrantType.CLIENT_CREDENTIALS.equals(authorization.getAuthorizationGrantType())) {
            return false;
        }
        PlatUser user = loginUser(authorization);
        return user == null || user.getSessionId() == null || !isCurrentUser(user)
                || !sessions.active(user, authorization.getRegisteredClientId());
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
        if (user.getPasswordExpiresAt() <= System.currentTimeMillis() || user.getRoles() == null
                || user.getPermissionVersions() == null || !user.getRoles().equals(user.getPermissionVersions().keySet())) {
            return false;
        }
        String password = versions.get(buildKey(ADMIN_PASSWORD_VERSION, user.getId()));
        if (password != null && !password.equals(user.getPasswordVersion())) {
            return false;
        }
        String freeze = versions.getOrDefault(buildKey(ADMIN_FREEZE_VERSION, user.getId()), INITIAL_VERSION);
        String identity = versions.getOrDefault(buildKey(ADMIN_USER_VERSION, user.getId()), INITIAL_VERSION);
        if (freeze.startsWith(FROZEN_PREFIX) || freeze.startsWith(PENDING_PREFIX) || !freeze.equals(user.getFreezeVersion())
                || identity.startsWith(PENDING_PREFIX) || !identity.equals(user.getUserVersion())) {
            return false;
        }
        for (String role : user.getRoles()) {
            String value = versions.getOrDefault(buildKey(ROLE_PERMISSION_VERSION, role), INITIAL_VERSION);
            if (value.startsWith(PENDING_PREFIX) || !value.equals(user.getPermissionVersions().get(role))) {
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
