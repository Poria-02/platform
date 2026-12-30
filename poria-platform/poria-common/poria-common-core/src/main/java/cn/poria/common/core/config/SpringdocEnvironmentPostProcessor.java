package cn.poria.common.core.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.util.Map;

/**
 * Springdoc 缺少配置时默认开放文档。网关和业务服务统一改为显式开启。
 */
public class SpringdocEnvironmentPostProcessor implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().addLast(new MapPropertySource("poriaSpringdocDefaults",
                Map.of("springdoc.api-docs.enabled", false)));
    }
}
