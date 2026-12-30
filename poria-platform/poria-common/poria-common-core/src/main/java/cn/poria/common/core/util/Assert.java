package cn.poria.common.core.util;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.exception.ServiceException;

/**
 * 业务断言失败时抛出 {@link ServiceException}，消息中的 {} 按参数顺序替换。
 */
public class Assert {

    public static void isTrue(boolean expression, String errorMsgTemplate, Object... params) {
        if (!expression) {
            throw new ServiceException(StrUtil.format(errorMsgTemplate, params));
        }
    }

    public static void isFalse(boolean expression, String errorMsgTemplate, Object... params) {
        if (expression) {
            throw new ServiceException(StrUtil.format(errorMsgTemplate, params));
        }
    }

    public static <T> T notNull(T object, String errorMsgTemplate, Object... params) {
        if (object == null) {
            throw new ServiceException(StrUtil.format(errorMsgTemplate, params));
        }
        return object;
    }

    public static void isNull(Object object, String errorMsgTemplate, Object... params) {
        if (object != null) {
            throw new ServiceException(StrUtil.format(errorMsgTemplate, params));
        }
    }

    public static void notBlank(String text, String errorMsgTemplate, Object... params) {
        if (StrUtil.isBlank(text)) {
            throw new ServiceException(StrUtil.format(errorMsgTemplate, params));
        }
    }
}
