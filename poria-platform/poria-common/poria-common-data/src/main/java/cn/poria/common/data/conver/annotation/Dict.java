package cn.poria.common.data.conver.annotation;

import cn.poria.common.data.conver.DictType;

import java.lang.annotation.*;

/**
 * 声明结果字段的字典类型、字典编码和转换后的写入位置。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Dict {


	/**
	 * 字典类型
	 * @return
	 */
	DictType dictType() default DictType.ITEM;

	/**
	 * 字典编码
	 * @return
	 */
	String dictCode();

	/**
	 * 字典code取值字段
	 * @return
	 */
	String key();

	/**
	 * 字典值绑定字段
	 * @return
	 */
	String value();


}
