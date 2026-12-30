package cn.poria.common.security.xss.core;

/**
 * 按配置对表单和 JSON 字符串执行过滤、转义或校验。
 *
 * @author L.cm
 */
public interface XssCleaner {

    default String clean(String value, XssType type) {
        return clean(null, value, type);
    }

    /** 字段名可为空，{@code type} 标识参数来自表单还是 JSON。 */
    String clean(String name, String value, XssType type);
}
