package cn.poria.common.security.xss.core;

import lombok.experimental.UtilityClass;
import org.springframework.util.ObjectUtils;

/** 当前 MVC 请求的忽略规则，由拦截器在请求结束或切换到异步处理时清除。 */
@UtilityClass
public class XssHolder {

    private static final ThreadLocal<XssIgnoreVo> TL = new ThreadLocal<>();

    /** 指定部分字段时，其余字段仍然需要清理。 */
    public static boolean isEnabled() {
        XssIgnoreVo ignore = TL.get();
        return ignore == null || ignore.getNames().length > 0;
    }

    static boolean isIgnore(String name) {
        XssIgnoreVo ignore = TL.get();
        return ignore != null
                && (ignore.getNames().length == 0 || ObjectUtils.containsElement(ignore.getNames(), name));
    }

    static XssIgnoreVo getIgnore() {
        return TL.get();
    }

    static void setIgnore(XssIgnoreVo ignoreVo) {
        TL.set(ignoreVo);
    }

    public static void remove() {
        TL.remove();
    }
}
