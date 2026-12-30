package cn.poria.common.excel.annotation;

import cn.poria.common.excel.head.HeadGenerator;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.apache.fesod.sheet.write.handler.WriteHandler;

import java.lang.annotation.*;

/** 配置导出文件、工作表和写入方式。 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ResponseExcel {

    /** 文件名不含扩展名，支持 SpEL 表达式，未指定时使用当前时间。 */
    String name() default "";

    /** 导出格式，同时决定文件扩展名。 */
    ExcelTypeEnum suffix() default ExcelTypeEnum.XLSX;

    /** 打开工作簿所需的密码。 */
    String password() default "";

    /** 按声明顺序配置工作表，至少保留一张。 */
    Sheet[] sheets() default @Sheet(sheetName = "sheet1");

    /** 是否在内存中构建工作簿。 */
    boolean inMemory() default false;

    /** 相对于模板目录的文件路径。 */
    String template() default "";

    /** 仅导出指定的 Java 字段，留空时不限制。 */
    String[] include() default {};

    /** 跳过指定的 Java 字段。 */
    String[] exclude() default {};

    /** 自定义写入处理器，可用于调整单元格样式。 */
    Class<? extends WriteHandler>[] writeHandler() default {};

    /** 导出时使用的字段转换器。 */
    Class<? extends Converter>[] converter() default {};

    /** 工作簿默认的表头生成器，单个工作表可覆盖。 */
    Class<? extends HeadGenerator> headGenerator() default HeadGenerator.class;

    /** 是否启用表头国际化。 */
    boolean i18nHeader() default false;

    /** 按模板占位符填充数据，开启时必须指定模板。 */
    boolean fill() default false;
}
