package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.kit.ExcelException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.converters.Converter;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

/**
 * 处理单层数据列表的导出，根据配置直接写表或填充模板。
 *
 * @author L.cm
 * @date 2020/3/29
 */
public class SingleSheetWriteHandler extends AbstractSheetWriteHandler {

    public SingleSheetWriteHandler(ExcelConfigProperties configProperties,
            ObjectProvider<List<Converter<?>>> converterProvider, WriterBuilderEnhancer excelWriterBuilderEnhance) {
        super(configProperties, converterProvider, excelWriterBuilderEnhance);
    }

    @Override
    public boolean support(Object data) {
        return data instanceof List<?> rows && !rows.isEmpty() && validRows(rows);
    }

    @Override
    public void check(ResponseExcel excel) {
        super.check(excel);
        if (excel.sheets().length != 1) {
            throw new ExcelException("单层列表只能导出一个工作表，多工作表请返回分组列表");
        }
    }

    @Override
    public void write(Object data, HttpServletResponse response, ResponseExcel excel) {
        writeRows((List<?>) data, null, response, excel);
    }

    @Override
    public boolean exportEmpty(Class<?> rowType, HttpServletResponse response, ResponseExcel responseExcel) {
        if (rowType == null || List.class.isAssignableFrom(rowType)) {
            return false;
        }
        prepareResponse(response, responseExcel);
        writeRows(List.of(), rowType, response, responseExcel);
        return true;
    }

    private void writeRows(List<?> rows, Class<?> emptyRowType, HttpServletResponse response,
            ResponseExcel responseExcel) {
        try (ExcelWriter excelWriter = getExcelWriter(response, responseExcel)) {
            writeSheet(excelWriter, responseExcel.sheets()[0], rows, emptyRowType, responseExcel);
        }
    }
}
