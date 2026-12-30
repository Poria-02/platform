package cn.poria.common.data.conver.annotation;

import java.lang.annotation.*;

/**
 * 指定需要填充默认值的结果字段及对应的公共参数键。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface DefaultValue {

    /** 仅当该字段为 null 或空白字符串时回填。 */
    String field();

    /** 提供默认值的公共参数键。 */
    String key();
}
