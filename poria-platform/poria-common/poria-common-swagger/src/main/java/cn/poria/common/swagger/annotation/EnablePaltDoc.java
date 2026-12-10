package cn.poria.common.swagger.annotation;

import cn.poria.common.swagger.config.SwaggerAutoConfiguration;
import cn.poria.common.swagger.support.SwaggerProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Import;

import java.lang.annotation.*;

/**
 * 注册 Swagger 配置属性并导入本模块的配置类。
 *
 * @date 2022-03-26
 */
@Target({ ElementType.TYPE })
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@EnableConfigurationProperties(SwaggerProperties.class)
@Import({ SwaggerAutoConfiguration.class })
public @interface EnablePaltDoc {

}
