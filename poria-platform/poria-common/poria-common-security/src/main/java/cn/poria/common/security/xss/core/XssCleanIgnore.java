package cn.poria.common.security.xss.core;

import java.lang.annotation.*;

/**
 * 跳过指定字段的 XSS 处理，方法注解优先于类注解。
 *
 * @author L.cm
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface XssCleanIgnore {

    /** 按字段名匹配，留空时跳过整个接口。 */
    String[] value() default {};
}
