package cn.poria.common.core.util;

import cn.hutool.core.util.StrUtil;

/**
 * 按姓名、证件号和手机号等规则生成带掩码的字符串。
 */
public class DesensitizedUtils {

    /**
     * 保留指定长度的前后缀，对中间每个字符重复一次掩码。
     *
     * @param origin 原文，可以为空
     * @param prefixNoMaskLen 保留的前缀长度，负数按 0 处理
     * @param suffixNoMaskLen 保留的后缀长度，负数按 0 处理
     * @param maskStr 每个被遮盖字符使用的替换文本
     * @return 前后缀覆盖全文时返回原文，否则返回脱敏后的文本
     */
    public static String desValue(String origin, int prefixNoMaskLen, int suffixNoMaskLen, String maskStr) {
        if (origin == null) {
            return null;
        }

        int start = Math.max(0, prefixNoMaskLen);
        int end = origin.length() - Math.max(0, suffixNoMaskLen);
        if (start >= end) {
            return origin;
        }
        String mask = String.valueOf(maskStr).repeat(end - start);
        return origin.substring(0, start) + mask + origin.substring(end);
    }

    /** 姓名只保留最后一位。 */
    public static String chineseName(String fullName) {
        return desValue(fullName, 0, 1, "*");
    }

    /** 身份证号保留前六位和后四位。 */
    public static String idCardNum(String id) {
        return desValue(id, 6, 4, "*");
    }

    /** 固定电话保留后四位。 */
    public static String fixedPhone(String num) {
        return desValue(num, 0, 4, "*");
    }

    /** 手机号保留前三位和后四位。 */
    public static String mobilePhone(String num) {
        return desValue(num, 3, 4, "*");
    }

    /** 地址固定保留前六个字符，其余用星号替换。 */
    public static String address(String address) {
        return desValue(address, 6, 0, "*");
    }

    /** 邮箱保留首字符和域名，缺少分隔符或前缀不足两位时返回原文。 */
    public static String email(String email) {
        if (email == null) {
            return null;
        }

        int index = StrUtil.indexOf(email, '@');
        if (index <= 1) {
            return email;
        }

        String preEmail = desValue(email.substring(0, index), 1, 0, "*");
        return preEmail + email.substring(index);
    }

    /** 银行卡号保留前六位和后四位。 */
    public static String bankCard(String cardNum) {
        return desValue(cardNum, 6, 4, "*");
    }

    /** 密码有值时统一显示为六个星号，隐藏实际长度。 */
    public static String password(String password) {
        return password == null ? null : "******";
    }

    /** 密钥最多保留末三位，左侧用星号补足六位。 */
    public static String key(String key) {
        if (key == null) {
            return null;
        }
        String suffix = key.substring(Math.max(0, key.length() - 3));
        return "*".repeat(6 - suffix.length()) + suffix;
    }
}
