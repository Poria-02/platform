package cn.poria.common.data.conver.annotation;

import java.lang.annotation.*;

/**
 * 声明标签分类、取值键、要提取的标签属性及回填字段。
 */
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface Tag {

    /** 标签分类编码。 */
    String tagKey();

    /** 返回对象中保存标签值的字段路径。 */
    String key();

    /** 回填标签属性的字段路径。 */
    String value();

    /** 要读取的标签属性，如 name、icon 或 color。 */
    String itemKey();
}
