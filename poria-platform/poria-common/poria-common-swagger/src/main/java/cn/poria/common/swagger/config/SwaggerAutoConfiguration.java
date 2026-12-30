package cn.poria.common.swagger.config;

import cn.poria.common.swagger.support.SwaggerProperties;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 为使用 {@code @EnablePlatDoc} 的服务配置文档信息和 Bearer 认证。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
public class SwaggerAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OpenAPI springOpenAPI(SwaggerProperties properties) {
        // 相对 /v3/api-docs 回退一级，网关访问时保留服务前缀，直连时使用根路径。
        return new OpenAPI()
                .info(new Info().title(properties.getTitle()).version(properties.getVersion()))
                .addServersItem(new Server().url("../"))
                .schemaRequirement("Bearer", new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer"))
                .addSecurityItem(new SecurityRequirement().addList("Bearer"));
    }
}
