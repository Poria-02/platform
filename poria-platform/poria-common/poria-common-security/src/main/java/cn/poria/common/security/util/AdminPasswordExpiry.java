package cn.poria.common.security.util;

import cn.hutool.core.date.DateUtil;

import java.util.Date;

/** 统一管理台登录、会话校验和过期改密的密码到期时间。未记录改密时间的账号须先改密。 */
public final class AdminPasswordExpiry {

    private AdminPasswordExpiry() {
    }

    public static long expiresAt(Date lastPwdUpdateTime, int validDays) {
        return lastPwdUpdateTime == null ? 0L : DateUtil.offsetDay(lastPwdUpdateTime, validDays).getTime();
    }

    public static boolean isExpired(Date lastPwdUpdateTime, int validDays) {
        return expiresAt(lastPwdUpdateTime, validDays) <= System.currentTimeMillis();
    }
}
