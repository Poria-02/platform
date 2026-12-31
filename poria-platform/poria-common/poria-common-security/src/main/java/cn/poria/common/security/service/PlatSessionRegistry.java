package cn.poria.common.security.service;

import cn.hutool.crypto.digest.DigestUtil;
import cn.poria.common.security.constant.PlatLoginType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.lang.Nullable;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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

/**
 * 按登录渠道和账号 ID 保存浏览器会话。授权码、访问令牌和刷新令牌引用相同的会话，
 * 同一账号的并发登录、跨端挤出和注销在同一把锁内处理。
 */
@Slf4j
@RequiredArgsConstructor
public final class PlatSessionRegistry {

    private final RedisTemplate<String, Object> redisTemplate;
    private final RedissonClient redissonClient;
    private final PlatAuthorizationVersionService versions;

    /** 仅交互登录创建新会话，先登记退出凭据，再替换账号的会话列表。 */
    public void registerSession(PlatUser user, String clientId, String policy, int maxSessions,
            int idleSeconds, int maxSeconds, String logoutProof) {
        Assert.hasText(logoutProof, "logout proof cannot be empty");
        bind(user, clientId, policy, maxSessions, idleSeconds, maxSeconds, logoutProof);
    }

    /** 单点登录沿用原会话，绑定其他客户端不会重置首次登录时间。 */
    public void bindClient(PlatUser user, String clientId, String policy, int maxSessions,
            int idleSeconds, int maxSeconds) {
        bind(user, clientId, policy, maxSessions, idleSeconds, maxSeconds, null);
    }

    private void bind(PlatUser user, String clientId, String policy, int maxSessions,
            int idleSeconds, int maxSeconds, @Nullable String logoutProof) {
        Assert.hasText(user.getId(), "用户 ID 不能为空");
        Assert.hasText(user.getLoginType(), "登录渠道不能为空");
        Assert.hasText(clientId, "客户端 ID 不能为空");
        Assert.isTrue(maxSessions > 0 && idleSeconds > 0 && maxSeconds >= idleSeconds, "会话策略参数无效");

        String sessionKey = key(user);
        boolean newLogin = logoutProof != null;
        String id = newLogin ? UUID.randomUUID().toString() : user.getSessionId();
        update(sessionKey, newLogin ? id : null, (sessions, now) -> {
            versions.checkClient(clientId);
            if (!versions.isCurrentUser(user)) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            sessions.removeIf(session -> !session.matchesVersion(user));
            if (newLogin) {
                sessions.add(new Session(id, Set.of(clientId), now, now, idleSeconds, maxSeconds,
                        user.getPasswordVersion(), user.getFreezeVersion(),
                        user.getUserVersion(), user.getPermissionVersions()));
            } else {
                Session session = sessions.stream().filter(item -> item.id().equals(id)).findFirst()
                        .orElseThrow(() -> new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT));
                sessions.set(sessions.indexOf(session), session.bindClient(clientId, idleSeconds, maxSeconds, now));
            }
            applyLoginPolicy(sessions, id, clientId, policy, maxSessions);
            if (newLogin) {
                rememberLogout(sessionKey, id, logoutProof, maxSeconds);
            }
        });
        if (newLogin) {
            user.setSessionId(id);
        }
    }

    /** 按初次登录顺序保留设备，超额时优先挤出目标客户端最早的其他会话。 */
    private void applyLoginPolicy(List<Session> sessions, String id, String clientId, String policy, int maxSessions) {
        switch (policy) {
            case "SINGLE" -> sessions.removeIf(session -> !session.id().equals(id));
            case "SINGLE_CLIENT", "LIMITED" -> {
                int limit = "SINGLE_CLIENT".equals(policy) ? 1 : maxSessions;
                List<Session> others = sessions.stream()
                        .filter(session -> !session.id().equals(id) && session.clients().contains(clientId))
                        .toList();
                if (others.size() >= limit) {
                    sessions.removeAll(others.subList(0, others.size() - limit + 1));
                }
            }
            case "MULTIPLE" -> { }
            default -> throw new IllegalArgumentException("登录策略无效");
        }
    }

    public boolean isSessionActive(PlatUser user) {
        return user != null && user.getSessionId() != null && versions.isCurrentUser(user)
                && active(user, null, redisTemplate.opsForValue().get(key(user)));
    }

    boolean active(PlatUser user, String clientId, Object value) {
        long now = System.currentTimeMillis();
        return value instanceof List<?> sessions && sessions.stream().anyMatch(item -> item instanceof Session session
                && session.id().equals(user.getSessionId()) && session.matchesVersion(user)
                && (clientId == null || session.clients().contains(clientId)) && session.expiresAt() > now);
    }

    /** 只有用户实际活动才更新空闲时间，换码、自动续期和令牌校验不更新。 */
    public void touchSession(PlatUser user) {
        if (user == null || user.getSessionId() == null) {
            return;
        }
        update(key(user), null, (sessions, now) -> {
            if (versions.isCurrentUser(user)) {
                sessions.replaceAll(session -> session.id().equals(user.getSessionId()) && session.matchesVersion(user)
                        ? session.touch(now) : session);
            }
        });
    }

    public void revokeSession(PlatUser user) {
        if (user != null && user.getSessionId() != null) {
            revoke(key(user), user.getSessionId());
        }
    }

    /** 登录时绑定同一浏览器的退出凭据。保留时间覆盖该会话的最长寿命和退出响应丢失后的重试。 */
    private void rememberLogout(String sessionKey, String id, String proof, int maxSeconds) {
        LogoutBinding binding = new LogoutBinding(sessionKey, DigestUtil.sha256Hex(id + ":" + proof));
        try {
            redisTemplate.opsForValue().set(logoutKey(id), binding, Duration.ofSeconds(maxSeconds).plusDays(1));
        } catch (RuntimeException ex) {
            // 会话列表尚未写入，即使 Redis 已收到凭据，也只清理本次登录的绑定。
            discardLogoutBinding(id, ex);
            throw ex;
        }
    }

    /** Cookie 已切号时，只有原浏览器的退出凭据可以撤销指定会话。会话编号本身只能用于核实已退出。 */
    public boolean retryLogout(String id, String proof) {
        if (id == null || id.length() != 36) {
            return false;
        }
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
        update(sessionKey, null, (sessions, now) -> sessions.removeIf(session -> session.id().equals(id)));
        // 只在撤销成功后记录结果。网络丢包后的重试不会再操作新账号。
        redisTemplate.opsForValue().set(logoutKey(id), Boolean.TRUE, Duration.ofDays(1));
    }

    private String logoutKey(String id) {
        return "token::logout::" + DigestUtil.sha256Hex(id);
    }

    /** 不保存浏览器 Cookie 原文、登录主体或令牌。 */
    private record LogoutBinding(String sessionKey, String digest) implements Serializable {
    }

    /** 调整部门、角色或删除账号时先变更身份版本，事务提交后再清理全部设备。 */
    public void invalidateAdminSessions(String userId) {
        versions.changeAdminIdentity(userId);
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            revokeAdmin(userId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    revokeAdmin(userId);
                } catch (RuntimeException ex) {
                    // 版本校验仍会拒绝旧会话，未清理的设备记录可自然过期。
                    log.warn("账号变更已提交，清理设备会话失败", ex);
                }
            }
        });
    }

    /** 与活动上报使用同一把锁，防止删除后被并发的旧会话写回。 */
    private void revokeAdmin(String userId) {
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

    private void update(String key, @Nullable String newSessionId, BiConsumer<List<Session>, Long> change) {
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
                return;
            }

            long expiresAt = sessions.stream().mapToLong(Session::expiresAt).max().orElseThrow();
            try {
                redisTemplate.opsForValue().set(key, sessions, Duration.ofMillis(expiresAt - now));
            } catch (RuntimeException ex) {
                if (newSessionId == null || !confirmLogin(key, newSessionId, ex)) {
                    throw ex;
                }
            }
        } finally {
            lock.unlock();
        }
    }

    /** 写入响应可能丢失。持锁回查，只有确认新会话未保存时才清理对应的退出凭据。 */
    private boolean confirmLogin(String key, String id, RuntimeException writeFailure) {
        Object stored;
        try {
            stored = redisTemplate.opsForValue().get(key);
        } catch (RuntimeException ex) {
            if (ex != writeFailure) {
                writeFailure.addSuppressed(ex);
            }
            return false;
        }
        if (stored instanceof List<?> sessions) {
            for (Object entry : sessions) {
                if (!(entry instanceof Session session)) {
                    return false;
                }
                if (id.equals(session.id())) {
                    return true;
                }
            }
        } else if (stored != null) {
            return false;
        }
        discardLogoutBinding(id, writeFailure);
        return false;
    }

    private void discardLogoutBinding(String id, RuntimeException writeFailure) {
        try {
            redisTemplate.delete(logoutKey(id));
        } catch (RuntimeException ex) {
            if (ex != writeFailure) {
                writeFailure.addSuppressed(ex);
            }
        }
    }

    /** 仅存放会话归属、版本和时间，避免复制用户资料和登录凭据。 */
    private record Session(String id, Set<String> clients, long created, long lastActive, int idleSeconds,
            int maxSeconds, String passwordVersion, String freezeVersion,
            String userVersion, Map<String, String> permissionVersions) implements Serializable {

        Session bindClient(String clientId, int idleTimeout, int maxLifetime, long now) {
            // 同一应用的旧注册版本不能通过静默续期或单点登录重新绑定。
            String publicId = PlatRedisOAuth2AuthorizationService.publicClientId(clientId);
            if (clients.stream().anyMatch(bound -> !bound.equals(clientId)
                    && PlatRedisOAuth2AuthorizationService.publicClientId(bound).equals(publicId))) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            Set<String> boundClients = new LinkedHashSet<>(clients);
            boundClients.add(clientId);
            Session bound = new Session(id, boundClients, created, lastActive,
                    Math.min(idleSeconds, idleTimeout), Math.min(maxSeconds, maxLifetime),
                    passwordVersion, freezeVersion, userVersion, permissionVersions);
            if (bound.expiresAt() <= now) {
                throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_GRANT);
            }
            return bound;
        }

        Session touch(long now) {
            return new Session(id, clients, created, now, idleSeconds, maxSeconds,
                    passwordVersion, freezeVersion, userVersion, permissionVersions);
        }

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
