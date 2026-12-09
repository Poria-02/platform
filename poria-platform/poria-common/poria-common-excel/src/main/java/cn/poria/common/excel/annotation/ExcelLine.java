package cn.poria.common.excel.annotation;

import java.lang.annotation.*;

/**
 * 标记接收 Excel 行号的 {@code Long} 字段，由默认导入监听器在该行通过校验后填写。
 */
@Documented
@Target({ ElementType.FIELD })
@Retention(RetentionPolicy.RUNTIME)
public @interface ExcelLine {

}
