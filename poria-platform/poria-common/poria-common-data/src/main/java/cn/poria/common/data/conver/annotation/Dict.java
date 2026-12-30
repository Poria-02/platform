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

    /** 普通列表字典或分级字典。 */
    DictType dictType() default DictType.ITEM;

    /** 字典编码。 */
    String dictCode();

    /** 返回对象中保存字典值的字段路径。 */
    String key();

    /** 回填字典名称的字段路径。 */
    String value();
}
