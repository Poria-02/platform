package cn.poria.common.excel;

import cn.poria.common.excel.aop.DynamicNameAspect;
import cn.poria.common.excel.aop.RequestExcelArgumentResolver;
import cn.poria.common.excel.aop.ResponseExcelReturnValueHandler;
import cn.poria.common.excel.config.ExcelConfigProperties;
import cn.poria.common.excel.processor.NameProcessor;
import cn.poria.common.excel.processor.NameSpelExpressionProcessor;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.apache.fesod.sheet.FesodSheet;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.util.Assert;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.HandlerMethodReturnValueHandler;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerAdapter;

import java.util.ArrayList;
import java.util.List;

/**
 * 注册 Excel 导入参数解析器和导出返回值处理器，并将它们接入 Spring MVC。
 *
 * @date 2020/3/29
 */
@AutoConfiguration(after = WebMvcAutoConfiguration.class)
@ConditionalOnClass({ RequestMappingHandlerAdapter.class, FesodSheet.class })
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnBean(RequestMappingHandlerAdapter.class)
@RequiredArgsConstructor
@Import(ExcelHandlerConfiguration.class)
@EnableConfigurationProperties(ExcelConfigProperties.class)
public class ResponseExcelAutoConfiguration {

    private final RequestMappingHandlerAdapter adapter;

    private final RequestExcelArgumentResolver requestExcelArgumentResolver;

    private final ResponseExcelReturnValueHandler responseExcelReturnValueHandler;

    @Bean
    @ConditionalOnMissingBean
    public NameProcessor nameProcessor() {
        return new NameSpelExpressionProcessor();
    }

    @Bean
    @ConditionalOnMissingBean
    public DynamicNameAspect dynamicNameAspect(NameProcessor nameProcessor) {
        return new DynamicNameAspect(nameProcessor);
    }

    /**
     * Excel 注解优先于 MVC 默认的参数绑定和 JSON 响应处理器。
     */
    @PostConstruct
    void registerExcelHandlers() {
        List<HandlerMethodArgumentResolver> resolvers = adapter.getArgumentResolvers();
        List<HandlerMethodReturnValueHandler> handlers = adapter.getReturnValueHandlers();
        Assert.state(resolvers != null && handlers != null, "Spring MVC 处理器尚未初始化");

        List<HandlerMethodArgumentResolver> argumentResolvers = new ArrayList<>(resolvers);
        argumentResolvers.addFirst(requestExcelArgumentResolver);
        adapter.setArgumentResolvers(argumentResolvers);

        List<HandlerMethodReturnValueHandler> returnValueHandlers = new ArrayList<>(handlers);
        returnValueHandlers.addFirst(responseExcelReturnValueHandler);
        adapter.setReturnValueHandlers(returnValueHandlers);
    }
}
