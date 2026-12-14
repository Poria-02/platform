package cn.poria.common.security.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/**
 * 管理台密码有效期策略。只记录最长会话期间使用过的策略，防止先缩短、后延长有效期时恢复已失效的会话。
 * 每次重新登录都按当前策略校验，既有会话还须满足登录以来每一段策略结束时的要求。
 */
public record AdminPasswordPolicy(String version, int days, List<Previous> previous) {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final long MAX_SESSION_MILLIS = Duration.ofDays(30).toMillis();

    public AdminPasswordPolicy {
        if (version == null || version.isBlank() || days <= 0) {
            throw new IllegalArgumentException("密码有效期配置无效");
        }
        previous = List.copyOf(previous);
    }

    public static AdminPasswordPolicy initial(int days) {
        return new AdminPasswordPolicy(UUID.randomUUID().toString(), days, List.of());
    }

    public AdminPasswordPolicy change(int validDays, long now) {
        if (validDays == days) {
            return this;
        }
        List<Previous> history = new ArrayList<>();
        history.add(new Previous(version, days, now));
        for (Previous item : previous) {
            if (item.until() > now - MAX_SESSION_MILLIS) {
                history.add(item);
            }
        }
        return new AdminPasswordPolicy(UUID.randomUUID().toString(), validDays, history);
    }

    public boolean valid(String loginVersion, long changedAt, long originalExpiry, long now) {
        if (loginVersion == null || changedAt <= 0 || originalExpiry <= 0) {
            return false;
        }
        if (version.equals(loginVersion)) {
            return originalExpiry > now;
        }
        Date updated = new Date(changedAt);
        if (AdminPasswordExpiry.expiresAt(updated, days) <= now) {
            return false;
        }
        for (Previous item : previous) {
            if (AdminPasswordExpiry.expiresAt(updated, item.days()) <= item.until()) {
                return false;
            }
            if (item.version().equals(loginVersion)) {
                return true;
            }
        }
        return false;
    }

    public String encode() {
        try {
            return JSON.writeValueAsString(this);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("密码策略序列化失败", ex);
        }
    }

    public static AdminPasswordPolicy decode(String value) {
        try {
            return JSON.readValue(value, AdminPasswordPolicy.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("密码策略读取失败", ex);
        }
    }

    /** 已结束的策略及其生效截止时间，按最近结束的策略在前排列。 */
    public record Previous(String version, int days, long until) {
    }
}
