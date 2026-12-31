package cn.poria.common.excel;

import cn.poria.common.excel.aop.RequestExcelArgumentResolver;
import cn.poria.common.excel.aop.ResponseExcelReturnValueHandler;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.converters.LocalDateStringConverter;
import cn.poria.common.excel.converters.LocalDateTimeStringConverter;
import cn.poria.common.excel.converters.LocalTimeStringConverter;
import cn.poria.common.excel.converters.LongStringConverter;
import cn.poria.common.excel.converters.StringArrayConverter;
import cn.poria.common.excel.enhance.DefaultWriterBuilderEnhancer;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.handler.ManySheetWriteHandler;
import cn.poria.common.excel.handler.SheetWriteHandler;
import cn.poria.common.excel.handler.SingleSheetWriteHandler;
import cn.poria.common.excel.head.I18nHeaderCellWriteHandler;
import lombok.RequiredArgsConstructor;
import org.apache.fesod.sheet.converters.Converter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;

import java.util.List;

/**
 * 配置导入解析器、单表和多表导出处理器及国际化表头。
 *
 * @author Hccake 2020/10/28
 * @version 1.0
 */
@RequiredArgsConstructor
public class ExcelHandlerConfiguration {

    /** 读写共用同一组内置转换器，业务自定义转换器按原有顺序覆盖。 */
    public static final List<Converter<?>> DEFAULT_CONVERTERS = List.of(
            LocalDateStringConverter.INSTANCE, LocalTimeStringConverter.INSTANCE, LocalDateTimeStringConverter.INSTANCE,
            LongStringConverter.INSTANCE, StringArrayConverter.INSTANCE, StringArrayConverter.DEFAULT_WRITE);

    private final ExcelConfigProperties configProperties;

    private final ObjectProvider<List<Converter<?>>> converterProvider;

    @Bean
    @ConditionalOnMissingBean
    public WriterBuilderEnhancer writerBuilderEnhancer() {
        return new DefaultWriterBuilderEnhancer();
    }

    @Bean
    @ConditionalOnMissingBean
    public SingleSheetWriteHandler singleSheetWriteHandler(WriterBuilderEnhancer enhancer) {
        return new SingleSheetWriteHandler(configProperties, converterProvider, enhancer);
    }

    @Bean
    @ConditionalOnMissingBean
    public ManySheetWriteHandler manySheetWriteHandler(WriterBuilderEnhancer enhancer) {
        return new ManySheetWriteHandler(configProperties, converterProvider, enhancer);
    }

    @Bean
    @ConditionalOnMissingBean
    public RequestExcelArgumentResolver requestExcelArgumentResolver() {
        return new RequestExcelArgumentResolver();
    }

    @Bean
    @ConditionalOnMissingBean
    public ResponseExcelReturnValueHandler responseExcelReturnValueHandler(
            List<SheetWriteHandler> sheetWriteHandlerList) {
        return new ResponseExcelReturnValueHandler(sheetWriteHandlerList);
    }

    @Bean
    @ConditionalOnBean(MessageSource.class)
    @ConditionalOnMissingBean
    public I18nHeaderCellWriteHandler i18nHeaderCellWriteHandler(MessageSource messageSource) {
        return new I18nHeaderCellWriteHandler(messageSource);
    }
}
