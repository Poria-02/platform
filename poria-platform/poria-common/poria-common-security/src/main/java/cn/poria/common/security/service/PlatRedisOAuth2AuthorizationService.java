package cn.poria.common.security.service;

import cn.hutool.core.collection.PartitionIter;
import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.security.util.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.lang.Nullable;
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
import org.springframework.util.Assert;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** 保存 OAuth2 授权和令牌索引，读取时同时核对授权版本和设备会话。 */
@RequiredArgsConstructor
public class PlatRedisOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private static final String AUTHORIZATION = "token";
    private static final String REVISION = PlatRedisOAuth2AuthorizationService.class.getName() + ".revision";
    private static final String ID = "id";
    private static final int TOKEN_BATCH_SIZE = 100;

    private static final Map<String, Class<? extends OAuth2Token>> TOKEN_TYPES = Map.of(
            OAuth2ParameterNames.CODE, OAuth2AuthorizationCode.class,
            OAuth2ParameterNames.ACCESS_TOKEN, OAuth2AccessToken.class,
            OAuth2ParameterNames.REFRESH_TOKEN, OAuth2RefreshToken.class,
            OAuth2ParameterNames.DEVICE_CODE, OAuth2DeviceCode.class,
            OAuth2ParameterNames.USER_CODE, OAuth2UserCode.class,
            OidcParameterNames.ID_TOKEN, OidcIdToken.class);

    private final RedisTemplate<String, Object> redisTemplate;
    private final RedissonClient redissonClient;
    private final PlatAuthorizationVersionService versionService;
    private final PlatSessionRegistry sessions;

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
                    || !isActive(authorization)) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            OAuth2Authorization.Token<OAuth2AuthorizationCode> code =
                    authorization.getToken(OAuth2AuthorizationCode.class);
            boolean exchanging = AuthorizationGrantType.AUTHORIZATION_CODE.equals(
                    authorization.getAuthorizationGrantType())
                    && authorization.getAccessToken() != null
                    && (current == null || current.getAccessToken() == null);
            if (exchanging && (current == null || code == null || !code.isInvalidated()
                    || !matches(current, OAuth2ParameterNames.CODE, code.getToken().getTokenValue()))) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }

            OAuth2Authorization saved = OAuth2Authorization.from(authorization)
                    .attribute(REVISION, UUID.randomUUID().toString()).build();
            Map<String, Duration> indexes = indexTtls(saved);
            indexes.values().removeIf(Duration::isZero);
            if (indexes.isEmpty()) {
                redisTemplate.delete(buildKey(ID, id));
            } else {
                // 索引仅保存授权 ID。主记录替换前后都要校验当前令牌值，轮换时旧索引无法解析到新令牌。
                indexes.forEach((key, ttl) -> redisTemplate.opsForValue().set(key, id, ttl));
                Duration ttl = indexes.values().stream().max(Duration::compareTo).orElseThrow();
                redisTemplate.opsForValue().set(buildKey(ID, id), saved, ttl);
            }
            if (current != null) {
                Set<String> obsolete = indexTtls(current).keySet();
                obsolete.removeAll(indexes.keySet());
                if (!obsolete.isEmpty()) {
                    redisTemplate.delete(obsolete);
                }
            }
        } finally {
            lock.unlock();
        }
    }

    /** 清理旧记录时需要全部索引。失效令牌的剩余时间记为零，保存时只写入仍有效的索引。 */
    private Map<String, Duration> indexTtls(OAuth2Authorization authorization) {
        Map<String, Duration> indexes = new HashMap<>();
        String state = authorization.getAttribute(OAuth2ParameterNames.STATE);
        if (state != null) {
            indexes.put(indexKey(OAuth2ParameterNames.STATE, state), Duration.ofMinutes(10));
        }

        long now = System.currentTimeMillis();
        TOKEN_TYPES.forEach((type, tokenClass) -> {
            OAuth2Authorization.Token<?> entry = authorization.getToken(tokenClass);
            if (entry == null) {
                return;
            }
            OAuth2Token token = entry.getToken();
            long ttl = entry.isActive() && token.getExpiresAt() != null
                    ? Math.max(0, token.getExpiresAt().toEpochMilli() - now) : 0;
            indexes.put(indexKey(type, token.getTokenValue()), Duration.ofMillis(ttl));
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
            Set<String> keys = new HashSet<>(indexTtls(current == null ? authorization : current).keySet());
            keys.add(buildKey(ID, id));
            redisTemplate.delete(keys);
        } finally {
            lock.unlock();
        }
    }

    @Override
    @Nullable
    public OAuth2Authorization findById(String id) {
        Assert.hasText(id, "id cannot be empty");
        OAuth2Authorization authorization = readById(id);
        return authorization != null && isActive(authorization) ? authorization : null;
    }

    private OAuth2Authorization readById(String id) {
        Object value = redisTemplate.opsForValue().get(buildKey(ID, id));
        return value instanceof OAuth2Authorization authorization ? authorization : null;
    }

    @Override
    @Nullable
    public OAuth2Authorization findByToken(String token, @Nullable OAuth2TokenType tokenType) {
        Assert.hasText(token, "token cannot be empty");
        if (tokenType != null) {
            String type = tokenType.getValue();
            if (!TOKEN_TYPES.containsKey(type) && !OAuth2ParameterNames.STATE.equals(type)) {
                return null;
            }
            Object id = redisTemplate.opsForValue().get(indexKey(type, token));
            return findMatchingAuthorization(id, type, token);
        }

        // 只有调用方未指定类型时才批量查找所有令牌索引。
        List<String> types = new ArrayList<>(TOKEN_TYPES.keySet());
        types.add(OAuth2ParameterNames.STATE);
        List<String> keys = types.stream().map(type -> indexKey(type, token)).toList();
        List<Object> ids = redisTemplate.opsForValue().multiGet(keys);
        Assert.state(ids != null && ids.size() == keys.size(), "读取令牌索引失败");
        for (int i = 0; i < ids.size(); i++) {
            OAuth2Authorization authorization = findMatchingAuthorization(ids.get(i), types.get(i), token);
            if (authorization != null) {
                return authorization;
            }
        }
        return null;
    }

    @Nullable
    private OAuth2Authorization findMatchingAuthorization(Object index, String type, String token) {
        if (!(index instanceof String id)) {
            return null;
        }
        OAuth2Authorization authorization = readById(id);
        return authorization != null && matches(authorization, type, token) && isActive(authorization)
                ? authorization : null;
    }

    private boolean matches(OAuth2Authorization authorization, String type, String token) {
        if (OAuth2ParameterNames.STATE.equals(type)) {
            return token.equals(authorization.getAttribute(OAuth2ParameterNames.STATE));
        }
        OAuth2Authorization.Token<?> entry = authorization.getToken(TOKEN_TYPES.get(type));
        return entry != null && entry.isActive() && token.equals(entry.getToken().getTokenValue());
    }

    private boolean isActive(OAuth2Authorization authorization) {
        Map<String, String> versions = versionService.readAuthorizationVersions(List.of(authorization));
        return isActive(authorization, versions, redisTemplate.opsForValue()::get);
    }

    /** 单条校验按需读取设备会话，分页直接使用该批次已读取的会话。 */
    private boolean isActive(OAuth2Authorization authorization, Map<String, String> versions,
            Function<String, Object> loadSession) {
        String registration = authorization.getRegisteredClientId();
        PlatUser user = SecurityUtils.getLoginUser(authorization);
        if (!versionService.matches(registration, user, versions)) {
            return false;
        }
        if (AuthorizationGrantType.CLIENT_CREDENTIALS.equals(authorization.getAuthorizationGrantType())) {
            return true;
        }
        return user != null && user.getSessionId() != null
                && sessions.active(user, registration, loadSession.apply(sessions.key(user)));
    }

    /** multiGet 按输入顺序返回，缺失的键只跳过自身，不能让后续账号的值错位。 */
    static <T> Map<String, T> readValues(RedisTemplate<String, T> template, Collection<String> keys) {
        if (keys.isEmpty()) {
            return Map.of();
        }
        List<T> values = template.opsForValue().multiGet(keys);
        Assert.state(values != null && values.size() == keys.size(), "读取授权数据失败");
        Map<String, T> result = new LinkedHashMap<>();
        int index = 0;
        for (String key : keys) {
            T value = values.get(index++);
            if (value != null) {
                result.put(key, value);
            }
        }
        return result;
    }

    /** 分批校验有效授权。当前页填满后继续统计总数，只保留去重用的授权 ID 和当前页记录。 */
    public Page<OAuth2Authorization> findActiveAccessTokens(Pageable pageable) {
        long offset = pageable.getOffset();
        int size = pageable.getPageSize();
        Set<String> seenIds = new HashSet<>();
        List<OAuth2Authorization> records = new ArrayList<>();

        // 只扫描摘要索引，避免反序列化旧版令牌记录。
        ScanOptions options = ScanOptions.scanOptions()
                .match(CacheConstants.PROJECT_OAUTH_ACCESS + "::sha256:*")
                .count(TOKEN_BATCH_SIZE)
                .build();
        try (Cursor<String> cursor = redisTemplate.scan(options)) {
            for (List<String> keys : new PartitionIter<>(cursor, TOKEN_BATCH_SIZE)) {
                for (OAuth2Authorization grant : loadActiveAccessTokens(keys)) {
                    // SCAN 可能返回重复的键。只有通过校验的授权才能参与去重和计数。
                    if (!seenIds.add(grant.getId())) {
                        continue;
                    }
                    if (seenIds.size() > offset && records.size() < size) {
                        records.add(grant);
                    }
                }
            }
        }
        return new PageImpl<>(records, pageable, seenIds.size());
    }

    /** 批量读取索引、授权、权限版本和设备会话，复用单条令牌的有效性校验。 */
    private List<OAuth2Authorization> loadActiveAccessTokens(List<String> accessKeys) {
        Map<String, Object> indexes = readValues(redisTemplate, accessKeys);
        Map<String, String> idByIndex = new LinkedHashMap<>();
        indexes.forEach((index, value) -> {
            if (value instanceof String id) {
                idByIndex.put(index, buildKey(ID, id));
            }
        });

        Map<String, Object> records = readValues(redisTemplate, new LinkedHashSet<>(idByIndex.values()));
        List<OAuth2Authorization> authorizations = new ArrayList<>();
        Set<String> sessionKeys = new LinkedHashSet<>();
        for (Map.Entry<String, String> entry : idByIndex.entrySet()) {
            if (!(records.get(entry.getValue()) instanceof OAuth2Authorization authorization)) {
                continue;
            }
            OAuth2Authorization.Token<OAuth2AccessToken> access = authorization.getAccessToken();
            if (access == null || !access.isActive()) {
                continue;
            }
            // 令牌轮换后，旧索引可能仍指向同一授权。
            String currentIndex = indexKey(OAuth2ParameterNames.ACCESS_TOKEN, access.getToken().getTokenValue());
            if (!entry.getKey().equals(currentIndex)) {
                continue;
            }
            authorizations.add(authorization);
            PlatUser user = SecurityUtils.getLoginUser(authorization);
            if (user != null && user.getSessionId() != null) {
                sessionKeys.add(sessions.key(user));
            }
        }

        Map<String, String> versions = versionService.readAuthorizationVersions(authorizations);
        Map<String, Object> devices = readValues(redisTemplate, sessionKeys);
        authorizations.removeIf(grant -> !isActive(grant, versions, devices::get));
        return authorizations;
    }

    private String indexKey(String type, String value) {
        return buildKey(type, "sha256:" + DigestUtil.sha256Hex(value));
    }

    static String buildKey(String type, String id) {
        return String.format("%s::%s::%s", AUTHORIZATION, type, id);
    }
}
