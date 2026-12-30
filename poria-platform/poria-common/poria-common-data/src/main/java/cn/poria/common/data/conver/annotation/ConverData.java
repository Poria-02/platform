package cn.poria.common.data.conver.annotation;

import java.lang.annotation.*;

/**
 * 声明单条结果字段转换规则，包括取值键、数据来源和目标字段。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ConverData {

    /** 返回对象中的取值路径，支持 user.deptId 等嵌套字段。 */
    String key();

    /** 回填路径。省略时将 key 末尾的 Id 替换为 Name。 */
    String value() default "";

    /** 匹配列，默认取 key 的末级字段并转为下划线命名。 */
    String dbKey() default "";

    /** 返回列，默认由回填路径推导。支持 MAX(字段) 按匹配列聚合。 */
    String dbValue() default "";

    /** 远程服务地址，可使用 ServiceNameConstants 中的配置。留空时查询本地数据。 */
    String serviceId() default "";

    /** 查询表名。 */
    String table();

    /** 单个等值条件，例如 status = 1 或 type = 'admin'。 */
    String condition() default "";
}
