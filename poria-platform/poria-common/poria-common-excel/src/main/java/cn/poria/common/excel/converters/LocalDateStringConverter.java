package cn.poria.common.excel.converters;

import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.metadata.GlobalConfiguration;
import org.apache.fesod.sheet.metadata.data.ReadCellData;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.metadata.property.ExcelContentProperty;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import static cn.poria.common.excel.converters.LocalDateTimeStringConverter.formatter;

/**
 * 默认使用 ISO 本地日期格式，列上配置的日期格式可覆盖默认值。
 *
 * @author L.cm
 */
public enum LocalDateStringConverter implements Converter<LocalDate> {

    /**
     * 实例
     */
    INSTANCE;

    @Override
    public Class<?> supportJavaTypeKey() {
        return LocalDate.class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        return CellDataTypeEnum.STRING;
    }

    @Override
    public LocalDate convertToJavaData(ReadCellData<?> cellData, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        return LocalDate.parse(cellData.getStringValue().trim(),
                formatter(contentProperty, DateTimeFormatter.ISO_LOCAL_DATE));
    }

    @Override
    public WriteCellData<String> convertToExcelData(LocalDate value, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        return new WriteCellData<>(value.format(formatter(contentProperty, DateTimeFormatter.ISO_LOCAL_DATE)));
    }
}
