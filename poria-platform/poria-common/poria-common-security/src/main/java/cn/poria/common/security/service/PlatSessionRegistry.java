package cn.poria.common.security.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.security.constant.PlatLoginType;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.util.Assert;

import java.io.Serializable;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

/**
 * 按登录渠道和账号 ID 保存浏览器会话。授权码、访问令牌和刷新令牌引用相同的会话，
 * 同一账号的并发登录、跨端挤出和注销在同一把锁内处理。
 */
@RequiredArgsConstructor
final class PlatSessionRegistry {

    private final RedisTemplate<String, Object> redisTemplate;
    private final RedissonClient redissonClient;
    private final Predicate<PlatUser> currentUser;

    /**
     * 首次登录分配标识，单点登录沿用原标识。跨客户端时收紧超时时间，并从首次登录开始计时。
     */
    void bind(PlatUser user, String clientId, String policy, int maxSessions, int idleSeconds, int maxSeconds,
              boolean newLogin) {
        Assert.hasText(user.getId(), "用户 ID 不能为空");
        Assert.hasText(user.getLoginType(), "登录渠道不能为空");
        Assert.hasText(clientId, "客户端 ID 不能为空");
        Assert.isTrue(maxSessions > 0 && idleSeconds > 0 && maxSeconds >= idleSeconds, "会话策略参数无效");
        String id = newLogin ? UUID.randomUUID().toString() : user.getSessionId();
        update(key(user), (sessions, now) -> {
            if (!currentUser.test(user)) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            sessions.removeIf(session -> !session.matchesVersion(user));
            if (newLogin) {
                sessions.add(new Session(id, Set.of(clientId), now, now, idleSeconds, maxSeconds,
                        user.getPasswordVersion(), user.getFreezeVersion(), user.getUserVersion(), user.getPermissionVersions()));
            } else {
                Session previous = sessions.stream().filter(session -> session.id().equals(id)).findFirst()
                        .orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT));
                // 同一应用的旧注册版本不能通过静默续期或单点登录重新绑定。
                String publicId = PlatRedisOAuth2AuthorizationService.publicClientId(clientId);
                if (previous.clients().stream().anyMatch(bound -> !bound.equals(clientId)
                        && PlatRedisOAuth2AuthorizationService.publicClientId(bound).equals(publicId))) {
                    throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
                }
                Set<String> clients = new LinkedHashSet<>(previous.clients());
                clients.add(clientId);
                Session bound = new Session(id, clients, previous.created(), previous.lastActive(),
                        Math.min(idleSeconds, previous.idleSeconds()), Math.min(maxSeconds, previous.maxSeconds()),
                        previous.passwordVersion(), previous.freezeVersion(), previous.userVersion(), previous.permissionVersions());
                if (bound.expiresAt() <= now) {
                    throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
                }
                sessions.set(sessions.indexOf(previous), bound);
            }
            switch (policy) {
                case "SINGLE" -> sessions.removeIf(session -> !session.id().equals(id));
                case "SINGLE_CLIENT", "LIMITED" -> {
                    int limit = "SINGLE_CLIENT".equals(policy) ? 1 : maxSessions;
                    List<Session> others = sessions.stream().filter(session -> !session.id().equals(id)
                            && session.clients().contains(clientId)).toList();
                    // 会话按登录先后排列，目标客户端超额时优先挤出最早登录的会话。
                    if (others.size() >= limit) {
                        sessions.removeAll(others.subList(0, others.size() - limit + 1));
                    }
                }
                case "MULTIPLE" -> { }
                default -> throw new IllegalArgumentException("登录策略无效");
            }
        });
        if (newLogin) {
            user.setSessionId(id);
        }
    }

    boolean active(PlatUser user, String clientId) {
        return active(user, clientId, redisTemplate.opsForValue().get(key(user)));
    }

    boolean active(PlatUser user, String clientId, Object value) {
        long now = System.currentTimeMillis();
        return value instanceof List<?> sessions && sessions.stream().anyMatch(item -> item instanceof Session session
                && session.id().equals(user.getSessionId()) && session.matchesVersion(user)
                && (clientId == null || session.clients().contains(clientId)) && session.expiresAt() > now);
    }

    void touch(PlatUser user) {
        update(key(user), (sessions, now) -> {
            if (currentUser.test(user)) {
                sessions.replaceAll(session -> session.id().equals(user.getSessionId()) && session.matchesVersion(user)
                        ? new Session(session.id(), session.clients(), session.created(), now, session.idleSeconds(),
                        session.maxSeconds(), session.passwordVersion(), session.freezeVersion(),
                        session.userVersion(), session.permissionVersions()) : session);
            }
        });
    }

    /** 登录时绑定同一浏览器的退出凭据。保留时间覆盖该会话的最长寿命和退出响应丢失后的重试。 */
    void rememberLogout(PlatUser user, String proof, int maxSeconds) {
        String id = user.getSessionId();
        LogoutBinding binding = new LogoutBinding(key(user), DigestUtil.sha256Hex(id + ":" + proof));
        redisTemplate.opsForValue().set(logoutKey(id), binding, Duration.ofSeconds(maxSeconds).plusDays(1));
    }

    void revoke(PlatUser user) {
        revoke(key(user), user.getSessionId());
    }

    /** Cookie 已切号时，只有原浏览器的退出凭据可以撤销指定会话。会话编号本身只能用于核实已退出。 */
    boolean retryLogout(String id, String proof) {
        Object value = redisTemplate.opsForValue().get(logoutKey(id));
        if (Boolean.TRUE.equals(value)) {
            return true;
        }
        if (!(value instanceof LogoutBinding binding)) {
            return false;
        }
        if (proof != null && binding.digest().equals(DigestUtil.sha256Hex(id + ":" + proof))) {
            revoke(binding.sessionKey(), id);
            return true;
        }
        Object stored = redisTemplate.opsForValue().get(binding.sessionKey());
        if (stored == null) {
            return true;
        }
        long now = System.currentTimeMillis();
        return stored instanceof List<?> items && items.stream().map(Session.class::cast)
                .noneMatch(item -> item.id().equals(id) && item.expiresAt() > now);
    }

    private void revoke(String sessionKey, String id) {
        update(sessionKey, (sessions, now) -> sessions.removeIf(session -> session.id().equals(id)));
        // 只在撤销成功后记录结果。网络丢包后的重试不会再操作新账号。
        redisTemplate.opsForValue().set(logoutKey(id), Boolean.TRUE, Duration.ofDays(1));
    }

    private String logoutKey(String id) {
        return "token::logout::" + DigestUtil.sha256Hex(id);
    }

    /** 不保存浏览器 Cookie 原文、登录主体或令牌。 */
    private record LogoutBinding(String sessionKey, String digest) implements Serializable {
    }

    /** 与活动上报使用同一把锁，防止删除后被并发的旧会话写回。 */
    void revokeAdmin(String userId) {
        String key = key(PlatLoginType.ADMIN_PASSWORD, userId);
        RLock lock = redissonClient.getLock(key + "::lock");
        lock.lock();
        try {
            redisTemplate.delete(key);
        } finally {
            lock.unlock();
        }
    }

    String key(PlatUser user) {
        return key(user.getLoginType(), user.getId());
    }

    private String key(String type, String id) {
        return "token::sessions::" + type + "::" + id;
    }

    private void update(String key, BiConsumer<List<Session>, Long> change) {
        RLock lock = redissonClient.getLock(key + "::lock");
        lock.lock();
        try {
            Object stored = redisTemplate.opsForValue().get(key);
            long now = System.currentTimeMillis();
            List<Session> sessions = new ArrayList<>();
            if (stored instanceof List<?> entries) {
                entries.stream().map(Session.class::cast).filter(session -> session.expiresAt() > now)
                        .forEach(sessions::add);
            }
            change.accept(sessions, now);
            if (sessions.isEmpty()) {
                redisTemplate.delete(key);
            } else {
                long expiresAt = sessions.stream().mapToLong(Session::expiresAt).max().orElseThrow();
                redisTemplate.opsForValue().set(key, sessions, Duration.ofMillis(expiresAt - now));
            }
        } finally {
            lock.unlock();
        }
    }

    /** 仅存放会话归属、版本和时间，避免复制用户资料和登录凭据。 */
    private record Session(String id, Set<String> clients, long created, long lastActive, int idleSeconds,
                           int maxSeconds, String passwordVersion, String freezeVersion,
                           String userVersion, Map<String, String> permissionVersions) implements Serializable {

        long expiresAt() {
            return Math.min(lastActive + idleSeconds * 1000L, created + maxSeconds * 1000L);
        }

        boolean matchesVersion(PlatUser user) {
            return Objects.equals(passwordVersion, user.getPasswordVersion())
                    && Objects.equals(freezeVersion, user.getFreezeVersion())
                    && Objects.equals(userVersion, user.getUserVersion())
                    && Objects.equals(permissionVersions, user.getPermissionVersions());
        }
    }
}
