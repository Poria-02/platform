package cn.poria.common.excel.converters;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.metadata.GlobalConfiguration;
import org.apache.fesod.sheet.metadata.data.ReadCellData;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.metadata.property.ExcelContentProperty;

import java.io.IOException;
import java.io.StringReader;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * 每个单元格存一条 CSV 记录，字段中的逗号、引号和换行由 CSV 规则转义。
 * 空数组和 null 均写为空单元格，单个空字符串以 {@code ""} 保留。
 *
 * @author L.cm
 */
public enum StringArrayConverter implements Converter<String[]> {

    INSTANCE,

    /** Fesod 写入 XLS 和 XLSX 时按 Java 类型查找转换器，单元格类型为空。 */
    DEFAULT_WRITE;

    /** 沿用原 String.join 对数组内 null 元素的写法。 */
    private static final CSVFormat WRITE_FORMAT = CSVFormat.RFC4180.builder().setNullString("null").get();

    @Override
    public Class<?> supportJavaTypeKey() {
        return String[].class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        return this == DEFAULT_WRITE ? null : CellDataTypeEnum.STRING;
    }

    @Override
    public String[] convertToJavaData(ReadCellData<?> cellData, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        String text = cellData == null ? null : cellData.getStringValue();
        if (text == null || text.isEmpty()) {
            return null;
        }
        if (text.indexOf('"') < 0) {
            return text.split(",", -1);
        }
        try (CSVParser parser = CSVFormat.RFC4180.parse(new StringReader(text))) {
            List<CSVRecord> records = parser.getRecords();
            if (records.size() != 1) {
                throw new IllegalArgumentException("一个单元格只能包含一条 CSV 记录");
            }
            return records.getFirst().values();
        } catch (IOException | UncheckedIOException e) {
            throw new IllegalArgumentException("字符串数组的 CSV 格式不正确", e);
        }
    }

    @Override
    public WriteCellData<String> convertToExcelData(String[] value, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        if (value == null || value.length == 0) {
            return new WriteCellData<>(CellDataTypeEnum.EMPTY);
        }
        return new WriteCellData<>(WRITE_FORMAT.format((Object[]) value));
    }
}
