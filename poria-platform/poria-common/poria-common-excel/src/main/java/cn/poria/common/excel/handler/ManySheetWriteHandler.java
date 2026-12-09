package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.annotation.Sheet;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.kit.ExcelException;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.converters.Converter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

/**
 * 处理嵌套列表的导出，将外层列表中的各组数据分别写入对应的工作表。
 *
 * @author L.cm
 * @date 2020/3/29
 */
public class ManySheetWriteHandler extends AbstractSheetWriteHandler {

    public ManySheetWriteHandler(ExcelConfigProperties configProperties,
                                 ObjectProvider<List<Converter<?>>> converterProvider, WriterBuilderEnhancer excelWriterBuilderEnhance) {
        super(configProperties, converterProvider, excelWriterBuilderEnhance);
    }

    /**
     * 当且仅当List不为空且List中的元素也是List 才返回true
     *
     * @param obj 返回对象
     * @return boolean
     */
    @Override
    public boolean support(Object obj) {
        if (obj instanceof List) {
            List<?> objList = (List<?>) obj;
            return !objList.isEmpty() && objList.getFirst() instanceof List;
        } else {
            throw new ExcelException("@ResponseExcel 返回值必须为List类型");
        }
    }

    @Override
    public void write(Object obj, HttpServletResponse response, ResponseExcel responseExcel) {
        List<?> objList = (List<?>) obj;
        Sheet[] sheets = responseExcel.sheets();
        try (ExcelWriter excelWriter = getExcelWriter(response, responseExcel)) {
            for (int i = 0; i < sheets.length; i++) {
                List<?> rows = (List<?>) objList.get(i);
                writeSheet(excelWriter, sheets[i], rows, null, responseExcel);
            }
        }
    }

}
