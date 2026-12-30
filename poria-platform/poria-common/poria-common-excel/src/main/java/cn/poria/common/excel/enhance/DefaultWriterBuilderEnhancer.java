package cn.poria.common.excel.enhance;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.head.HeadGenerator;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.builder.ExcelWriterSheetBuilder;

/**
 * 默认的写入构建器增强器，直接返回传入的工作簿和工作表构建器。
 *
 * @author Hccake 2020/12/18
 * @version 1.0
 */
public class DefaultWriterBuilderEnhancer implements WriterBuilderEnhancer {

    @Override
    public ExcelWriterBuilder enhanceExcel(ExcelWriterBuilder writerBuilder, HttpServletResponse response,
            ResponseExcel responseExcel, String templatePath) {
        return writerBuilder;
    }

    @Override
    public ExcelWriterSheetBuilder enhanceSheet(ExcelWriterSheetBuilder writerSheetBuilder, Integer sheetNo,
            String sheetName, Class<?> dataClass, String template, Class<? extends HeadGenerator> headEnhancerClass) {
        return writerSheetBuilder;
    }
}
