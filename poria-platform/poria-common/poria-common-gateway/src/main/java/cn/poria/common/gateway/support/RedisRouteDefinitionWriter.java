package cn.poria.common.gateway.support;

import cn.hutool.json.JSONUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.core.util.SpringContextHolder;
import cn.poria.common.gateway.vo.RouteDefinitionVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springdoc.core.properties.AbstractSwaggerUiConfigProperties;
import org.springdoc.core.properties.SwaggerUiConfigProperties;
import org.springframework.cloud.gateway.event.RefreshRoutesEvent;
import org.springframework.cloud.gateway.route.RouteDefinition;
import org.springframework.cloud.gateway.route.RouteDefinitionRepository;
import org.springframework.cloud.gateway.support.NameUtils;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * @date 2018/10/31
 * <p>
 * 从 Redis 加载动态路由，并在刷新成功后通知网关。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisRouteDefinitionWriter implements RouteDefinitionRepository {

	private final ReactiveRedisTemplate<String, RouteDto> routeRedisTemplate;

	private final ReactiveStringRedisTemplate redisTemplate;

	private final RouteCacheHolder routeCache = new RouteCacheHolder();

	private final AtomicLong refreshSequence = new AtomicLong();

	private long publishedSequence;

	// 只共享正在进行的首次读取。完成后使用本地快照，失败后下次请求可重试。
	private final Mono<List<RouteDefinitionVo>> initialLoad = loadRoutes(false).cache(Duration.ZERO);

	@Override
	public Mono<Void> save(Mono<RouteDefinition> route) {
		return route.flatMap(r -> {
			RouteDto routeDto = new RouteDto();
			routeDto.setRouteId(r.getId());
			if (r instanceof RouteDefinitionVo vo) {
				routeDto.setRouteName(vo.getRouteName());
			}
			routeDto.setPredicates(JSONUtil.toJsonStr(r.getPredicates()));
			routeDto.setFilters(JSONUtil.toJsonStr(r.getFilters()));
			routeDto.setUri(r.getUri().toString());
			routeDto.setOrder(r.getOrder());
			routeDto.setMetadata(JSONUtil.toJsonStr(r.getMetadata()));
			log.info("保存路由信息{}", routeDto);
			return routeRedisTemplate.<String, RouteDto>opsForHash()
					.put(CacheConstants.ROUTE_KEY, r.getId(), routeDto)
					.then(redisTemplate.convertAndSend(CacheConstants.ROUTE_JVM_RELOAD_TOPIC, "新增路由信息,网关缓存更新"))
					.then();
		});
	}

	@Override
	public Mono<Void> delete(Mono<String> routeId) {
		return routeId.flatMap(id -> {
			log.info("删除路由信息{}", id);
			return routeRedisTemplate.opsForHash().remove(CacheConstants.ROUTE_KEY, id)
					.then(redisTemplate.convertAndSend(CacheConstants.ROUTE_JVM_RELOAD_TOPIC, "删除路由信息,网关缓存更新"))
					.then();
		});
	}

	/**
	 * 动态路由入口
	 * <p>
	 * 首次加载读取 Redis，后续读取最近一次完整发布的快照。
	 * @return 当前路由定义
	 */
	@Override
	public Flux<RouteDefinition> getRouteDefinitions() {
		return Flux.defer(() -> {
			List<RouteDefinitionVo> routeList = routeCache.getRouteList();
			if (routeList != null) {
				log.debug("内存路由定义条数：{}，{}", routeList.size(), routeList);
				return Flux.fromIterable(routeList);
			}

			return initialLoad.flatMapMany(Flux::fromIterable);
		});
	}

	public Mono<List<RouteDefinitionVo>> reloadRoutes() {
		return loadRoutes(true);
	}

	private Mono<List<RouteDefinitionVo>> loadRoutes(boolean notifyGateway) {
		return Mono.defer(() -> {
			long sequence = refreshSequence.incrementAndGet();
			// 等待订阅期间可能已有刷新完成，首次加载不能覆盖该快照。
			List<RouteDefinitionVo> cached = routeCache.getRouteList();
			if (!notifyGateway && cached != null) {
				return Mono.just(cached);
			}
			return routeRedisTemplate.<String, RouteDto>opsForHash().values(CacheConstants.ROUTE_KEY)
					.collectList()
					.map(values -> replaceRoutes(sequence, values, notifyGateway));
		});
	}

	private synchronized List<RouteDefinitionVo> replaceRoutes(long sequence, List<RouteDto> values, boolean notifyGateway) {
		// 较早开始的读取可能较晚完成，不能覆盖已发布的新快照。
		if (sequence < publishedSequence) {
			return routeCache.getRouteList();
		}
		List<RouteDefinitionVo> routes = routeCache.setRouteList(values);
		publishedSequence = sequence;
		if (log.isInfoEnabled()) {
			log.info("Redis 路由定义条数：{}，{}", values.size(), JSONUtil.toJsonStr(values));
		}

		try {
			SwaggerUiConfigProperties swaggerUiConfigProperties = SpringContextHolder.getBean(SwaggerUiConfigProperties.class);
			swaggerUiConfigProperties.setUrls(routes.stream().flatMap(routeDefinition -> routeDefinition.getPredicates().stream()
					.filter(predicateDefinition -> "Path".equalsIgnoreCase(predicateDefinition.getName()))
					.map(predicateDefinition ->
							swaggerUrl(routeDefinition.getId() + "-" + routeDefinition.getRouteName(),
									predicateDefinition.getArgs().get(NameUtils.GENERATED_NAME_PREFIX + "0").replace("/**", "")
							)
					)).collect(Collectors.toSet()));
		} catch (Exception e) {
			log.error("加载swagger路由失败:{}",e.getMessage());
		}
		if (log.isInfoEnabled()) {
			log.info("刷新路由:{}", JSONUtil.toJsonStr(routes));
		}
		if (notifyGateway) {
			SpringContextHolder.publishEvent(new RefreshRoutesEvent(this));
		}
		return routes;
	}

	private AbstractSwaggerUiConfigProperties.SwaggerUrl swaggerUrl(String name , String path){
		AbstractSwaggerUiConfigProperties.SwaggerUrl swaggerUrl = new AbstractSwaggerUiConfigProperties.SwaggerUrl();
		swaggerUrl.setName(name);
		swaggerUrl.setUrl(String.format( "%s/v3/api-docs", path));
		return swaggerUrl;
	}

}
