package cn.poria.common.data.conver.annotation;

import java.lang.annotation.*;

/**
 * 在一个方法上组合多条字典转换规则。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Dicts {

    Dict[] value();
}
