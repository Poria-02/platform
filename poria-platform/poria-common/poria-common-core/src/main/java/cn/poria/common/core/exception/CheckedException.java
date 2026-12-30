package cn.poria.common.core.exception;

import lombok.NoArgsConstructor;

import java.io.Serial;

/**
 * 包装可在调用链中直接传播的异常信息或原始原因。
 */
@NoArgsConstructor
public class CheckedException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 1L;

    public CheckedException(String message) {
        super(message);
    }

    public CheckedException(Throwable cause) {
        super(cause);
    }

    public CheckedException(String message, Throwable cause) {
        super(message, cause);
    }

    public CheckedException(String message, Throwable cause, boolean enableSuppression, boolean writableStackTrace) {
        super(message, cause, enableSuppression, writableStackTrace);
    }
}
