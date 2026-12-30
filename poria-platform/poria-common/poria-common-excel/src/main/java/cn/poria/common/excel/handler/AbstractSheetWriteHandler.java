package cn.poria.common.excel.handler;

import cn.poria.common.excel.ExcelHandlerConfiguration;
import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.annotation.Sheet;
import cn.poria.common.excel.aop.DynamicNameAspect;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.enhance.WriterBuilderEnhancer;
import cn.poria.common.excel.head.HeadGenerator;
import cn.poria.common.excel.head.HeadMeta;
import cn.poria.common.excel.head.I18nHeaderCellWriteHandler;
import cn.poria.common.excel.kit.ExcelException;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.SneakyThrows;
import org.apache.fesod.sheet.ExcelWriter;
import org.apache.fesod.sheet.FesodSheet;
import org.apache.fesod.sheet.converters.Converter;
import org.apache.fesod.sheet.converters.ConverterKeyBuild;
import org.apache.fesod.sheet.write.builder.ExcelWriterBuilder;
import org.apache.fesod.sheet.write.builder.ExcelWriterSheetBuilder;
import org.apache.fesod.sheet.write.handler.WriteHandler;
import org.apache.fesod.sheet.write.metadata.WriteSheet;
import org.apache.fesod.sheet.write.metadata.holder.WriteWorkbookHolder;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;

/**
 * 处理单表和多表共用的下载响应、模板加载、转换器注册和表头构建。
 *
 * @author L.cm
 * @date 2020/3/31
 */
@RequiredArgsConstructor
public abstract class AbstractSheetWriteHandler implements SheetWriteHandler, ApplicationContextAware {

    private static final DateTimeFormatter FILE_NAME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private final ExcelConfigProperties configProperties;

    private final ObjectProvider<List<Converter<?>>> converterProvider;

    private final WriterBuilderEnhancer excelWriterBuilderEnhance;

    private ApplicationContext applicationContext;

    @Getter
    @Setter
    @Autowired(required = false)
    private I18nHeaderCellWriteHandler i18nHeaderCellWriteHandler;

    @Override
    public void check(ResponseExcel excel) {
        if (excel.sheets().length == 0) {
            throw new ExcelException("@ResponseExcel 至少需要配置一个工作表");
        }
        if (excel.fill() && !StringUtils.hasText(excel.template())) {
            throw new ExcelException("填充模式需要指定 Excel 模板");
        }
        if (StringUtils.hasText(excel.template()) && !templateResource(excel.template()).exists()) {
            throw new ExcelException("找不到 Excel 模板：" + excel.template());
        }
    }

    private ClassPathResource templateResource(String template) {
        return new ClassPathResource(configProperties.getTemplatePath() + "/" + template);
    }

    protected boolean validRows(List<?> rows) {
        return rows.stream().allMatch(row -> row != null && !(row instanceof List<?>));
    }

    @Override
    public void export(Object data, HttpServletResponse response, ResponseExcel excel) {
        prepareResponse(response, excel);
        write(data, response, excel);
    }

    protected void prepareResponse(HttpServletResponse response, ResponseExcel excel) {
        check(excel);
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        String name = attributes == null ? null
                : (String) attributes.getAttribute(DynamicNameAspect.EXCEL_NAME_KEY, RequestAttributes.SCOPE_REQUEST);
        if (!StringUtils.hasText(name) && !excel.name().contains("#")) {
            name = excel.name();
        }
        if (!StringUtils.hasText(name)) {
            name = LocalDateTime.now().format(FILE_NAME_FORMAT);
        }
        String fileName = name + excel.suffix().getValue();
        String contentType = MediaTypeFactory.getMediaType(fileName)
                .map(MediaType::toString)
                .orElse("application/vnd.ms-excel");
        response.setContentType(contentType);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                "attachment;filename*=utf-8''" + UriUtils.encode(fileName, StandardCharsets.UTF_8));
    }

    protected void writeSheet(ExcelWriter excelWriter, Sheet sheetConfig, List<?> rows, Class<?> emptyRowType,
            ResponseExcel responseExcel) {
        writeSheet(excelWriter, sheetConfig, rows, emptyRowType, responseExcel, 0);
    }

    protected void writeSheet(ExcelWriter excelWriter, Sheet sheetConfig, List<?> rows, Class<?> emptyRowType,
            ResponseExcel responseExcel, int sheetIndex) {
        Class<?> dataClass = rows.isEmpty() ? emptyRowType : rows.getFirst().getClass();
        WriteSheet writeSheet = sheet(sheetConfig, dataClass, responseExcel.template(), responseExcel.headGenerator());
        // 模板按位置定位，未指定编号时使用注解中的声明顺序。
        if (StringUtils.hasText(responseExcel.template()) && writeSheet.getSheetNo() == null) {
            writeSheet.setSheetNo(sheetIndex);
        }
        if (responseExcel.fill()) {
            excelWriter.fill(rows, writeSheet);
        } else {
            excelWriter.write(rows, writeSheet);
        }
    }

    /** 注册内置转换器，再应用容器、注解和业务扩展提供的写入配置。 */
    @SneakyThrows(IOException.class)
    public ExcelWriter getExcelWriter(HttpServletResponse response, ResponseExcel responseExcel) {
        ExcelWriterBuilder writerBuilder = FesodSheet.write(response.getOutputStream())
                .autoCloseStream(true)
                .excelType(responseExcel.suffix())
                .inMemory(responseExcel.inMemory());
        ExcelHandlerConfiguration.DEFAULT_CONVERTERS.forEach(writerBuilder::registerConverter);

        if (StringUtils.hasText(responseExcel.password())) {
            writerBuilder.password(responseExcel.password());
        }

        if (responseExcel.include().length != 0) {
            writerBuilder.includeColumnFieldNames(Arrays.asList(responseExcel.include()));
        }

        if (responseExcel.exclude().length != 0) {
            writerBuilder.excludeColumnFieldNames(Arrays.asList(responseExcel.exclude()));
        }

        for (Class<? extends WriteHandler> clazz : responseExcel.writeHandler()) {
            writerBuilder.registerWriteHandler(BeanUtils.instantiateClass(clazz));
        }

        // 开启国际化头信息处理
        if (responseExcel.i18nHeader() && i18nHeaderCellWriteHandler != null) {
            writerBuilder.registerWriteHandler(i18nHeaderCellWriteHandler);
        }

        // 自定义注入的转换器
        registerCustomConverter(writerBuilder);

        for (Class<? extends Converter> clazz : responseExcel.converter()) {
            writerBuilder.registerConverter(BeanUtils.instantiateClass(clazz));
        }

        String templatePath = configProperties.getTemplatePath();
        if (StringUtils.hasText(responseExcel.template())) {
            writerBuilder.withTemplate(templateResource(responseExcel.template()).getInputStream());
        }

        writerBuilder = excelWriterBuilderEnhance.enhanceExcel(writerBuilder, response, responseExcel, templatePath);

        ExcelWriter excelWriter = writerBuilder.build();
        WriteWorkbookHolder writeWorkbookHolder = excelWriter.writeContext().writeWorkbookHolder();
        List<Converter<?>> customConverters = writeWorkbookHolder.getCustomConverterList();
        if (customConverters != null) {
            // XLS 和 XLSX 写出时按 Java 类型匹配转换器，补齐自定义转换器的注册键。
            for (Converter<?> converter : customConverters) {
                ConverterKeyBuild.ConverterKey converterKey =
                        ConverterKeyBuild.buildKey(converter.supportJavaTypeKey());
                writeWorkbookHolder.converterMap().put(converterKey, converter);
            }
        }
        return excelWriter;
    }

    /** 注册容器中的自定义转换器。 */
    public void registerCustomConverter(ExcelWriterBuilder builder) {
        converterProvider.ifAvailable(converters -> converters.forEach(builder::registerConverter));
    }

    /** 优先使用当前工作表的表头生成器，未指定时沿用工作簿配置。 */
    public WriteSheet sheet(Sheet sheet, Class<?> dataClass, String template,
            Class<? extends HeadGenerator> bookHeadGenerator) {
        Integer sheetNo = sheet.sheetNo() >= 0 ? sheet.sheetNo() : null;
        String sheetName = sheet.sheetName();
        ExcelWriterSheetBuilder builder = StringUtils.hasText(template)
                ? FesodSheet.writerSheet(sheetNo)
                : FesodSheet.writerSheet(sheetNo, sheetName);

        Class<? extends HeadGenerator> generator = sheet.headGenerateClass() == HeadGenerator.class
                ? bookHeadGenerator : sheet.headGenerateClass();
        if (generator == HeadGenerator.class) {
            generator = null;
        }
        if (generator != null) {
            HeadMeta head = applicationContext.getBean(generator).head(dataClass);
            builder.head(head.getHead());
            builder.excludeColumnFieldNames(head.getIgnoreHeadFields());
        } else if (dataClass != null) {
            builder.head(dataClass);
            if (sheet.excludes().length > 0) {
                builder.excludeColumnFieldNames(Arrays.asList(sheet.excludes()));
            }
            if (sheet.includes().length > 0) {
                builder.includeColumnFieldNames(Arrays.asList(sheet.includes()));
            }
        }
        return excelWriterBuilderEnhance
                .enhanceSheet(builder, sheetNo, sheetName, dataClass, template, generator)
                .build();
    }

    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }
}
