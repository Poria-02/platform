package cn.poria.common.excel.enhance;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.head.HeadGenerator;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.builder.ExcelWriterSheetBuilder;

/**
 * 分别提供工作簿和工作表的构建扩展点，供调用方调整写入设置。
 *
 * @author Hccake 2020/12/18
 * @version 1.0
 */
public interface WriterBuilderEnhancer {

    /** 在创建工作簿前调整写入配置，返回后续使用的构建器。 */
    ExcelWriterBuilder enhanceExcel(ExcelWriterBuilder writerBuilder, HttpServletResponse response,
            ResponseExcel responseExcel, String templatePath);

    /**
     * 创建工作表前调整写入配置。编号从 0 开始，未指定时传入 {@code null}。
     * 使用模板时按编号定位工作表，缺省时沿用声明顺序。
     */
    ExcelWriterSheetBuilder enhanceSheet(ExcelWriterSheetBuilder writerSheetBuilder, Integer sheetNo, String sheetName,
            Class<?> dataClass, String template, Class<? extends HeadGenerator> headEnhancerClass);
}
