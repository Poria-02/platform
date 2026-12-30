package cn.poria.common.security.xss.core;

import lombok.extern.slf4j.Slf4j;

/**
 * xss 数据处理类型
 */
@Slf4j
public enum XssType {

    FORM,
    JACKSON;

    /** 保留原有调用签名，校验失败时仅使用固定提示。 */
    public RuntimeException getXssException(String name, String input, String message) {
        return new XssValidationException();
    }
}
