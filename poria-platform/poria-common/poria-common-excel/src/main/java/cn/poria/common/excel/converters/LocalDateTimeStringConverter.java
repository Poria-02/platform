package cn.poria.common.excel.converters;

import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.enums.CellDataTypeEnum;
import org.apache.fesod.sheet.metadata.GlobalConfiguration;
import org.apache.fesod.sheet.metadata.data.ReadCellData;
import org.apache.fesod.sheet.metadata.data.WriteCellData;
import org.apache.fesod.sheet.metadata.property.ExcelContentProperty;
import org.apache.fesod.sheet.util.DateUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalAccessor;

/**
 * 读入时根据列配置或输入文本选择时间格式，写出时默认保留到秒。
 *
 * @author L.cm
 */
public enum LocalDateTimeStringConverter implements Converter<LocalDateTime> {

    /**
     * 实例
     */
    INSTANCE;

    private static final DateTimeFormatter DEFAULT_FORMAT = strictFormatter(DateUtils.DATE_FORMAT_19);

    @Override
    public Class<?> supportJavaTypeKey() {
        return LocalDateTime.class;
    }

    @Override
    public CellDataTypeEnum supportExcelTypeKey() {
        return CellDataTypeEnum.STRING;
    }

    @Override
    public LocalDateTime convertToJavaData(ReadCellData<?> cellData, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        String value = cellData.getStringValue().trim();
        DateTimeFormatter format = formatter(contentProperty, null);
        if (format == null) {
            format = switch (value.length()) {
                case 10 -> DateTimeFormatter.ISO_LOCAL_DATE;
                case 14 -> strictFormatter(DateUtils.DATE_FORMAT_14);
                case 17 -> strictFormatter(DateUtils.DATE_FORMAT_17);
                case 19 -> value.contains("/")
                        ? strictFormatter(DateUtils.DATE_FORMAT_19_FORWARD_SLASH)
                        : DEFAULT_FORMAT;
                default -> throw new IllegalArgumentException("无法识别日期时间格式");
            };
        }
        TemporalAccessor parsed = format.parseBest(value, LocalDateTime::from, LocalDate::from);
        return parsed instanceof LocalDate date ? date.atStartOfDay() : LocalDateTime.from(parsed);
    }

    @Override
    public WriteCellData<String> convertToExcelData(LocalDateTime value, ExcelContentProperty contentProperty,
            GlobalConfiguration globalConfiguration) {
        return new WriteCellData<>(value.format(formatter(contentProperty, DEFAULT_FORMAT)));
    }

    static DateTimeFormatter formatter(ExcelContentProperty property, DateTimeFormatter defaultFormat) {
        if (property == null || property.getDateTimeFormatProperty() == null) {
            return defaultFormat;
        }
        return strictFormatter(property.getDateTimeFormatProperty().getFormat());
    }

    // 严格校验日期，避免 2 月 30 日被自动修正。yyyy 格式需要默认公元纪元。
    private static DateTimeFormatter strictFormatter(String pattern) {
        return new DateTimeFormatterBuilder().appendPattern(pattern)
            .parseDefaulting(ChronoField.ERA, 1)
            .toFormatter()
            .withResolverStyle(ResolverStyle.STRICT);
    }
}
