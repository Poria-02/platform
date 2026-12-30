package cn.poria.gateway.config;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.gateway.support.RouteCacheHolder;
import cn.poria.common.gateway.vo.RouteDefinitionVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.properties.AbstractSwaggerUiConfigProperties.SwaggerUrl;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.event.RefreshRoutesResultEvent;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springdoc.core.utils.Constants.DEFAULT_API_DOCS_URL;

/**
 * 网关路由生效后，使用同一份本地快照更新 Swagger UI 的服务列表。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SwaggerRouteListener {

    // 网关转发时会去掉第一段服务前缀，例如 /upms/** 对应 /upms/v3/api-docs。
    private static final Pattern SERVICE_PATH = Pattern.compile("/([a-zA-Z0-9_-][a-zA-Z0-9_.-]*)/\\*\\*");

    private final RouteCacheHolder routeCache;

    private final ObjectProvider<SwaggerUiConfigProperties> swaggerUi;

    @Value("${swagger.ignore-providers:}")
    private String ignoreProviders;

    @EventListener
    public void refreshUrls(RefreshRoutesResultEvent event) {
        if (!event.isSuccess()) {
            log.warn("网关路由刷新失败，保留当前 Swagger 文档列表", event.getThrowable());
            return;
        }

        SwaggerUiConfigProperties config = swaggerUi.getIfAvailable();
        List<RouteDefinitionVo> routes = routeCache.getRouteList();
        if (config == null || routes == null) {
            return;
        }

        List<String> ignored = StrUtil.splitTrim(ignoreProviders, ',');
        Set<SwaggerUrl> urls = new LinkedHashSet<>();
        for (RouteDefinitionVo route : routes) {
            String prefix = servicePrefix(route);
            if (prefix == null || ignored.contains(prefix) || ignored.contains(route.getId())
                    || ignored.contains(route.getUri().getHost())) {
                continue;
            }
            String name = StrUtil.isNotBlank(route.getRouteName())
                    ? route.getId() + "-" + route.getRouteName() : route.getId();
            // Springdoc 按分组名去重，同一前缀只显示一次。
            urls.add(new SwaggerUrl(prefix, "/" + prefix + DEFAULT_API_DOCS_URL, name));
        }
        config.setUrls(urls);
    }

    private String servicePrefix(RouteDefinitionVo route) {
        for (PredicateDefinition predicate : route.getPredicates()) {
            if (predicate == null || !"Path".equalsIgnoreCase(predicate.getName()) || predicate.getArgs() == null) {
                continue;
            }
            // Path 可同时配置多个路径，取第一个能转发文档的服务前缀。
            String patterns = String.join(",", predicate.getArgs().values());
            for (String path : StrUtil.splitTrim(patterns, ',')) {
                Matcher matcher = SERVICE_PATH.matcher(path);
                if (matcher.matches()) {
                    return matcher.group(1);
                }
            }
        }
        return null;
    }
}
