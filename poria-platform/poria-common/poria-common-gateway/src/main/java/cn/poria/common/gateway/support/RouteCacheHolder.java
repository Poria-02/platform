package cn.poria.common.gateway.support;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.gateway.vo.RouteDefinitionVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.FilterDefinition;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 校验整批路由后替换本地快照，校验失败时保留上次结果。
 *
 * @date 2019-08-16
 */
@Slf4j
@Component
public class RouteCacheHolder {

    // null 表示尚未加载，空列表表示已发布的路由表为空。
    private volatile List<RouteDefinitionVo> routes;

    /**
     * 获取当前路由，尚未加载时返回 null。
     */
    public List<RouteDefinitionVo> getRouteList() {
        return routes;
    }

    /**
     * 全部路由转换成功后再替换缓存，避免单条配置异常影响现有路由。
     */
    public List<RouteDefinitionVo> setRouteList(List<RouteDto> routeList) {
        if (log.isInfoEnabled()) {
            log.info("转换路由:{}", JSONUtil.toJsonStr(routeList));
        }
        List<RouteDefinitionVo> nextRoutes = new ArrayList<>(routeList.size());
        Set<String> routeIds = new HashSet<>();
        for (RouteDto route : routeList) {
            if (StrUtil.isBlank(route.getRouteId()) || !routeIds.add(route.getRouteId())) {
                throw new IllegalArgumentException("路由标识为空或重复");
            }
            URI uri = URI.create(StrUtil.blankToDefault(route.getUri(), ""));
            if (!uri.isAbsolute()) {
                throw new IllegalArgumentException("路由目标地址不合法");
            }

            RouteDefinitionVo vo = new RouteDefinitionVo();
            vo.setId(route.getRouteId());
            vo.setRouteName(route.getRouteName());
            vo.setUri(uri);
            String predicates = StrUtil.blankToDefault(route.getPredicates(), "[]");
            String filters = StrUtil.blankToDefault(route.getFilters(), "[]");
            vo.setPredicates(JSONUtil.toList(predicates, PredicateDefinition.class));
            vo.setFilters(JSONUtil.toList(filters, FilterDefinition.class));
            if (route.getOrder() != null) {
                vo.setOrder(route.getOrder());
            }
            if (StrUtil.isNotBlank(route.getMetadata())) {
                vo.setMetadata(JSONUtil.parseObj(route.getMetadata()));
            }
            nextRoutes.add(vo);
        }
        routes = List.copyOf(nextRoutes);
        return routes;
    }
}
