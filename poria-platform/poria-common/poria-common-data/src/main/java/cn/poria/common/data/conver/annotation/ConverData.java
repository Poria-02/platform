package cn.poria.common.data.conver.annotation;


import java.lang.annotation.*;

/**
 * 声明单条结果字段转换规则，包括取值键、数据来源和目标字段。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface ConverData {

	/**
	 * 绑定原始字段
	 * @return
	 */
	String key();

	/**
	 * 绑定结果字段 ,如果该字段为空,key为Id结尾的话,该字段自动替换为Name结尾
	 * @return
	 */
	String value() default "";

	/**
	 * 数据库原始字段 如果为空将使用key转换成下划线的形式
	 * @return
	 */
	String dbKey() default "";

	/**
	 * 数据库绑定字段,如果为空将使用value转换成下划线的形式
	 * @return
	 */

	String dbValue() default  "";
	/** 远程服务地址，可使用 ServiceNameConstants 中的配置。留空时查询本地数据。 */
	String serviceId() default "";

	/**
	 * 表名
	 * @return
	 */
	String table() ;

	String condition() default "";

}
