package cn.poria.common.excel.handler;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.annotation.Sheet;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.kit.ExcelException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.support.ExcelTypeEnum;
import org.springframework.beans.factory.ObjectProvider;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 处理嵌套列表的导出，将外层列表中的各组数据分别写入对应的工作表。
 *
 * @author L.cm
 * @date 2020/3/29
 */
public class ManySheetWriteHandler extends AbstractSheetWriteHandler {

    public ManySheetWriteHandler(ExcelConfigProperties configProperties,
                                 ObjectProvider<List<Converter<?>>> converterProvider, WriterBuilderEnhancer enhancer) {
        super(configProperties, converterProvider, enhancer);
    }

    @Override
    public boolean support(Object data) {
        return data instanceof List<?> groups && !groups.isEmpty() && groups.getFirst() instanceof List<?>;
    }

    @Override
    public void check(ResponseExcel excel) {
        super.check(excel);
        Sheet[] sheets = excel.sheets();
        if (excel.suffix() == ExcelTypeEnum.CSV && sheets.length > 1) {
            throw new ExcelException("CSV 文件只能导出一个工作表");
        }

        // Fesod 会将同名或同编号的工作表合并，写入前先检查配置。
        Set<Integer> numbers = new HashSet<>();
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (int i = 0; i < sheets.length; i++) {
            Sheet sheet = sheets[i];
            int number = sheet.sheetNo() >= 0 ? sheet.sheetNo() : i;
            if (!numbers.add(number)) {
                throw new ExcelException("工作表编号重复：" + number);
            }
            if (excel.template().isBlank() && !names.add(sheet.sheetName())) {
                throw new ExcelException("工作表名称重复：" + sheet.sheetName());
            }
        }
    }

    @Override
    public void export(Object data, Class<?> rowType, HttpServletResponse response, ResponseExcel excel) {
        List<?> groups = (List<?>) data;
        checkGroups(groups, excel.sheets().length);
        prepareResponse(response, excel);
        writeSheets(groups, rowType, response, excel);
    }

    @Override
    public void write(Object data, HttpServletResponse response, ResponseExcel excel) {
        List<?> groups = (List<?>) data;
        checkGroups(groups, excel.sheets().length);
        writeSheets(groups, null, response, excel);
    }

    private void checkGroups(List<?> groups, int sheetCount) {
        if (groups.size() != sheetCount) {
            throw new ExcelException("配置了 " + sheetCount + " 个工作表，实际返回 " + groups.size() + " 组数据");
        }
        for (int i = 0; i < groups.size(); i++) {
            if (!(groups.get(i) instanceof List<?> rows) || !validRows(rows)) {
                throw new ExcelException("第 " + (i + 1) + " 个工作表需要提供有效的行列表");
            }
        }
    }

    private void writeSheets(List<?> groups, Class<?> rowType, HttpServletResponse response, ResponseExcel excel) {
        Sheet[] sheets = excel.sheets();
        try (ExcelWriter writer = getExcelWriter(response, excel)) {
            for (int i = 0; i < sheets.length; i++) {
                writeSheet(writer, sheets[i], (List<?>) groups.get(i), rowType, excel, i);
            }
        }
    }

}
