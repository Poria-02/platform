

package cn.poria.common.gateway.support;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.gateway.vo.RouteDefinitionVo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.FilterDefinition;
import org.springframework.cloud.gateway.handler.predicate.PredicateDefinition;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * @date 2019-08-16
 * <p>
 * 路由缓存工具类
 */
@Slf4j
public class RouteCacheHolder {

	// null 表示尚未加载，空列表表示已发布的路由表为空。
	private volatile List<RouteDefinitionVo> routes;

	/**
	 * 获取缓存的全部对象
	 * @return routeList
	 */
	public List<RouteDefinitionVo> getRouteList() {
		return routes;
	}

	/**
	 * 更新缓存
	 * @param routeList 缓存列表
	 */
	public List<RouteDefinitionVo> setRouteList(List<RouteDto> routeList) {

		log.info("转换路由:{}",JSONUtil.toJsonStr(routeList));
		List<RouteDefinitionVo> nextRoutes = new ArrayList<>(routeList.size());
		Set<String> routeIds = new HashSet<>();
		for (RouteDto route : routeList) {
			if (StrUtil.isBlank(route.getRouteId()) || !routeIds.add(route.getRouteId())) {
				throw new IllegalArgumentException("路由标识为空或重复");
			}
			RouteDefinitionVo vo = new RouteDefinitionVo();
			vo.setId(route.getRouteId());
			vo.setRouteName(route.getRouteName());
			JSONArray predicatesArray = JSONUtil.parseArray(StrUtil.blankToDefault(route.getPredicates(), "[]"));
			List<PredicateDefinition> predicateDefinitionList = predicatesArray.toList(PredicateDefinition.class);
			JSONArray filtersArray = JSONUtil.parseArray(StrUtil.blankToDefault(route.getFilters(), "[]"));
			List<FilterDefinition> filterDefinitionList = filtersArray.toList(FilterDefinition.class);
			vo.setPredicates(predicateDefinitionList);
			vo.setFilters(filterDefinitionList);
			URI uri = URI.create(route.getUri());
			if (!uri.isAbsolute()) {
				throw new IllegalArgumentException("路由目标地址不合法");
			}
			vo.setUri(uri);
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
