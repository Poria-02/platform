package cn.poria.common.security.xss.core;

import cn.poria.common.core.exception.ServiceException;

/** 区分 XSS 校验失败和普通参数绑定错误，异常中不保留用户输入。 */
public class XssValidationException extends ServiceException {

    public static final String MESSAGE = "请求参数包含不允许的 HTML 内容";

    public XssValidationException() {
        super(MESSAGE);
    }
}
