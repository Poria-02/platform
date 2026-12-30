package cn.poria.common.feign.annotation;

import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.core.annotation.AliasFor;

import java.lang.annotation.*;

/**
 * 启用平台 Feign 客户端，默认扫描 cn.poria。
 *
 * @date 2020-02-08
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@EnableFeignClients
public @interface EnablePlatFeignClients {

    @AliasFor(annotation = EnableFeignClients.class, attribute = "basePackages")
    String[] value() default {"cn.poria"};

    @AliasFor(annotation = EnableFeignClients.class)
    String[] basePackages() default {"cn.poria"};

    /** 额外扫描这些类所在的包。 */
    @AliasFor(annotation = EnableFeignClients.class)
    Class<?>[] basePackageClasses() default {};

    @AliasFor(annotation = EnableFeignClients.class)
    Class<?>[] defaultConfiguration() default {};

    /** 显式指定客户端时，跳过包扫描。 */
    @AliasFor(annotation = EnableFeignClients.class)
    Class<?>[] clients() default {};
}
