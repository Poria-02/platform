package cn.poria.common.security.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.ServiceNameConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.security.constant.PlatLoginType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.serializer.RedisSerializer;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.Assert;
import org.springframework.web.client.RestTemplate;

import java.security.Principal;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * @date 2022/5/27
 */
@RequiredArgsConstructor
public class PlatRedisOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private final static Long TIMEOUT = 10L;

    private static final String AUTHORIZATION = "token";

    private static final String ADMIN_PASSWORD_VERSION = "admin_password_version";

    private static final String ADMIN_FREEZE_VERSION = "admin_freeze_version";
    private static final String FROZEN_PREFIX = "frozen:";
    private static final String INITIAL_FREEZE_VERSION = "initial";

    private static final DefaultRedisScript<Long> RESTORE_VERSION = new DefaultRedisScript<>("""
            if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
            if ARGV[2] == '' then return redis.call('DEL', KEYS[1]) end
            redis.call('SET', KEYS[1], ARGV[2])
            return 1
            """, Long.class);

    private final RedisTemplate<String, Object> redisTemplate;
    private final StringRedisTemplate stringRedisTemplate;
    private final RestTemplate restTemplate;

    @Value(ServiceNameConstants.UPMS_SERVICE)
    private String upmsUrl;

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
        return version == null ? INITIAL_FREEZE_VERSION : version;
    }

    public void changeAdminFreezeState(String userId, boolean frozen) {
        String version = (frozen ? FROZEN_PREFIX : "") + UUID.randomUUID();
        writeVersion(buildKey(ADMIN_FREEZE_VERSION, userId), version);
    }

    private void writeVersion(String key, String version) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            String previous = stringRedisTemplate.opsForValue().get(key);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status == STATUS_ROLLED_BACK) {
                        stringRedisTemplate.execute(RESTORE_VERSION, List.of(key), version, previous == null ? "" : previous);
                    }
                }
            });
        }
        stringRedisTemplate.opsForValue().set(key, version);
    }

    @Override
    public void save(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");
        if (isRevoked(authorization)) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
        }

        if (isState(authorization)) {
            String token = authorization.getAttribute("state");
            redisTemplate.setValueSerializer(RedisSerializer.java());
            redisTemplate.opsForValue().set(buildKey(OAuth2ParameterNames.STATE, token), authorization, TIMEOUT,
                    TimeUnit.MINUTES);
        }

        if (isCode(authorization)) {
            OAuth2Authorization.Token<OAuth2AuthorizationCode> authorizationCode = authorization
                    .getToken(OAuth2AuthorizationCode.class);
            OAuth2AuthorizationCode authorizationCodeToken = authorizationCode.getToken();
            long between = ChronoUnit.MINUTES.between(authorizationCodeToken.getIssuedAt(),
                    authorizationCodeToken.getExpiresAt());
            redisTemplate.setValueSerializer(RedisSerializer.java());
            redisTemplate.opsForValue().set(buildKey(OAuth2ParameterNames.CODE, authorizationCodeToken.getTokenValue()),
                    authorization, between, TimeUnit.MINUTES);
        }

        if (isRefreshToken(authorization)) {
            OAuth2RefreshToken refreshToken = authorization.getRefreshToken().getToken();
            long between = ChronoUnit.SECONDS.between(refreshToken.getIssuedAt(), refreshToken.getExpiresAt());
            redisTemplate.setValueSerializer(RedisSerializer.java());
            redisTemplate.opsForValue().set(buildKey(OAuth2ParameterNames.REFRESH_TOKEN, refreshToken.getTokenValue()),
                    authorization, between, TimeUnit.SECONDS);
        }

        if (isAccessToken(authorization)) {
            OAuth2AccessToken accessToken = authorization.getAccessToken().getToken();
            long between = ChronoUnit.SECONDS.between(accessToken.getIssuedAt(), accessToken.getExpiresAt());
            redisTemplate.setValueSerializer(RedisSerializer.java());
            redisTemplate.opsForValue().set(buildKey(OAuth2ParameterNames.ACCESS_TOKEN, accessToken.getTokenValue()),
                    authorization, between, TimeUnit.SECONDS);
        }
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        Assert.notNull(authorization, "authorization cannot be null");

        List<String> keys = new ArrayList<>();
        if (isState(authorization)) {
            String token = authorization.getAttribute("state");
            keys.add(buildKey(OAuth2ParameterNames.STATE, token));
        }

        if (isCode(authorization)) {
            OAuth2Authorization.Token<OAuth2AuthorizationCode> authorizationCode = authorization
                    .getToken(OAuth2AuthorizationCode.class);
            OAuth2AuthorizationCode authorizationCodeToken = authorizationCode.getToken();
            keys.add(buildKey(OAuth2ParameterNames.CODE, authorizationCodeToken.getTokenValue()));
        }

        if (isRefreshToken(authorization)) {
            OAuth2RefreshToken refreshToken = authorization.getRefreshToken().getToken();
            keys.add(buildKey(OAuth2ParameterNames.REFRESH_TOKEN, refreshToken.getTokenValue()));
        }

        if (isAccessToken(authorization)) {
            OAuth2AccessToken accessToken = authorization.getAccessToken().getToken();
            keys.add(buildKey(OAuth2ParameterNames.ACCESS_TOKEN, accessToken.getTokenValue()));
        }
        redisTemplate.delete(keys);
    }

    @Override
    @Nullable
    public OAuth2Authorization findById(String id) {
        throw new UnsupportedOperationException();
    }

    @Override
    @Nullable
    public OAuth2Authorization findByToken(String token, @Nullable OAuth2TokenType tokenType) {
        Assert.hasText(token, "token cannot be empty");
        Assert.notNull(tokenType, "tokenType cannot be empty");
        redisTemplate.setValueSerializer(RedisSerializer.java());
        OAuth2Authorization authorization = (OAuth2Authorization) redisTemplate.opsForValue().get(buildKey(tokenType.getValue(), token));
        return authorization == null || isRevoked(authorization) ? null : authorization;
    }

    private boolean isRevoked(OAuth2Authorization authorization) {
        PlatUser user = adminUser(authorization);
        if (user == null) {
            return false;
        }
        List<String> versions = stringRedisTemplate.opsForValue().multiGet(List.of(
                buildKey(ADMIN_PASSWORD_VERSION, user.getId()), buildKey(ADMIN_FREEZE_VERSION, user.getId())));
        return !matchesVersions(user, versions.get(0), versions.get(1));
    }

    private PlatUser adminUser(OAuth2Authorization authorization) {
        Object principal = authorization.getAttribute(Principal.class.getName());
        if (principal instanceof Authentication authentication && authentication.getPrincipal() instanceof PlatUser user
                && PlatLoginType.ADMIN_PASSWORD.equals(user.getLoginType())) {
            return user;
        }
        return null;
    }

    private boolean matchesVersions(PlatUser user, String passwordVersion, String freezeVersion) {
        if (passwordVersion != null && (user.getPassword() == null
                || !passwordVersion.equals(DigestUtil.sha256Hex(user.getPassword())))) {
            return false;
        }
        String issuedVersion = user.getFreezeVersion();
        if (issuedVersion == null) {
            issuedVersion = INITIAL_FREEZE_VERSION;
            if (freezeVersion == null) {
                freezeVersion = resolveLegacyFreezeVersion(user.getId());
            }
        }
        return freezeVersion == null ? INITIAL_FREEZE_VERSION.equals(issuedVersion)
                : !freezeVersion.startsWith(FROZEN_PREFIX) && freezeVersion.equals(issuedVersion);
    }

    // 历史令牌没有冻结版本。首次遇到该账号才核对 UPMS，避免继续接受上线前已冻结的会话。
    private String resolveLegacyFreezeVersion(String userId) {
        String key = buildKey(ADMIN_FREEZE_VERSION, userId);
        String version = stringRedisTemplate.opsForValue().get(key);
        if (version != null) {
            return version;
        }
        HttpHeaders headers = new HttpHeaders();
        headers.set(SecurityConstants.FROM, SecurityConstants.FROM_IN);
        R<Boolean> result = restTemplate.exchange(upmsUrl + "/user/session/frozen/{userId}", HttpMethod.GET,
                new HttpEntity<>(headers), new ParameterizedTypeReference<R<Boolean>>() {}, userId).getBody();
        if (result == null || !result.isSuccess() || result.getData() == null) {
            throw new IllegalStateException("无法核实管理端账号冻结状态");
        }
        version = result.getData() ? FROZEN_PREFIX : INITIAL_FREEZE_VERSION;
        if (Boolean.TRUE.equals(stringRedisTemplate.opsForValue().setIfAbsent(key, version))) {
            return version;
        }
        // 状态变更与首次查询并发时，以实际写入的版本为准。
        return Objects.requireNonNull(stringRedisTemplate.opsForValue().get(key), "无法核实管理端账号冻结状态");
    }

    /**
     * 批量读取账号密码和冻结状态，分页只计算有效会话。
     */
    public List<OAuth2Authorization> findActiveAccessTokens(List<String> accessKeys) {
        List<OAuth2Authorization> authorizations = redisTemplate.opsForValue().multiGet(accessKeys).stream()
                .filter(Objects::nonNull).map(OAuth2Authorization.class::cast).toList();
        List<String> userIds = authorizations.stream().map(this::adminUser).filter(Objects::nonNull)
                .map(PlatUser::getId).distinct().toList();
        if (userIds.isEmpty()) {
            return authorizations;
        }
        List<String> versionKeys = new ArrayList<>();
        Map<String, Integer> offsets = new HashMap<>();
        for (String userId : userIds) {
            offsets.put(userId, versionKeys.size());
            versionKeys.add(buildKey(ADMIN_PASSWORD_VERSION, userId));
            versionKeys.add(buildKey(ADMIN_FREEZE_VERSION, userId));
        }
        List<String> versions = stringRedisTemplate.opsForValue().multiGet(versionKeys);
        return authorizations.stream().filter(authorization -> {
            PlatUser user = adminUser(authorization);
            if (user == null) {
                return true;
            }
            int offset = offsets.get(user.getId());
            return matchesVersions(user, versions.get(offset), versions.get(offset + 1));
        }).toList();
    }

    private String buildKey(String type, String id) {
        return String.format("%s::%s::%s", AUTHORIZATION, type, id);
    }

    private static boolean isState(OAuth2Authorization authorization) {
        return Objects.nonNull(authorization.getAttribute("state"));
    }

    private static boolean isCode(OAuth2Authorization authorization) {
        OAuth2Authorization.Token<OAuth2AuthorizationCode> authorizationCode = authorization
                .getToken(OAuth2AuthorizationCode.class);
        return Objects.nonNull(authorizationCode);
    }

    private static boolean isRefreshToken(OAuth2Authorization authorization) {
        return Objects.nonNull(authorization.getRefreshToken());
    }

    private static boolean isAccessToken(OAuth2Authorization authorization) {
        return Objects.nonNull(authorization.getAccessToken());
    }

}
