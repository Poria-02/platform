package cn.poria.common.core.requestlock;

import java.lang.annotation.*;

/**
 * 按业务键控制并发请求，锁键由 SpEL 表达式生成。
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequestLock {

    /** 例如 {@code "'ADD_ORDER_' + #request.orderId"}，也可通过 {@code #p0} 引用第一个参数。 */
    String key();

    /** 获取锁的最长等待秒数，默认在同一业务键被占用时立即拒绝。 */
    int waitTime() default 0;

    /** 持有锁的租期，单位为秒。 */
    int leaseTime() default 180;
}
