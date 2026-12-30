package cn.poria.common.seata;

import org.springframework.boot.autoconfigure.AutoConfigurationImportFilter;
import org.springframework.boot.autoconfigure.AutoConfigurationMetadata;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.util.ClassUtils;

/**
 * 统一控制两个 Starter 的装配，避免重复接收事务 ID 或强制依赖 Feign。
 */
public class SeataAutoConfigurationFilter implements AutoConfigurationImportFilter, EnvironmentAware {

    private boolean enabled;

    @Override
    public void setEnvironment(Environment environment) {
        enabled = environment.getProperty("seata.enabled", Boolean.class, true);
    }

    @Override
    public boolean[] match(String[] autoConfigurationClasses, AutoConfigurationMetadata metadata) {
        boolean[] matches = new boolean[autoConfigurationClasses.length];
        for (int i = 0; i < autoConfigurationClasses.length; i++) {
            String name = autoConfigurationClasses[i];
            if (name == null) {
                continue;
            }
            // 部分 HTTP 和 Feign 自动配置没有检查 seata.enabled。
            if (!enabled) {
                matches[i] = !name.startsWith("com.alibaba.cloud.seata.")
                        && !name.startsWith("org.apache.seata.spring.boot.autoconfigure.");
                continue;
            }

            // 由 Apache 接收 MVC 请求中的事务 ID，使用 Feign 的服务由 Alibaba 负责透传。
            matches[i] = switch (name) {
                case "com.alibaba.cloud.seata.web.SeataHandlerInterceptorConfiguration" -> false;
                case "com.alibaba.cloud.seata.feign.SeataFeignClientAutoConfiguration" ->
                        ClassUtils.isPresent("feign.RequestInterceptor", null);
                default -> true;
            };
        }
        return matches;
    }
}
