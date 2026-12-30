package cn.poria.common.swagger.annotation;

import cn.poria.common.swagger.config.SwaggerAutoConfiguration;
import cn.poria.common.swagger.support.SwaggerProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

import java.lang.annotation.*;

/**
 * 启用当前服务的 OpenAPI 文档配置。
 *
 * @date 2022-03-26
 */
@Target({ ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@EnableConfigurationProperties(SwaggerProperties.class)
@Import(SwaggerAutoConfiguration.class)
public @interface EnablePlatDoc {

}
