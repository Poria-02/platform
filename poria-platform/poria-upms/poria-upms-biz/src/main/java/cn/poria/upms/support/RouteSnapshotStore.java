package cn.poria.upms.support;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.dto.RouteDto;
import cn.poria.common.core.exception.ServiceException;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** 在发布锁内读取并校验路由，原子替换 Redis 快照后通知网关重新加载。 */
@Component
@RequiredArgsConstructor
public class RouteSnapshotStore {

    /** 空列表会清除旧快照，非空列表先写临时键，完整写入后再替换正式键。 */
    private static final DefaultRedisScript<Long> REPLACE = new DefaultRedisScript<>("""
            if #ARGV > 1 then
                for i = 2, #ARGV, 2 do
                    redis.call('HSET', KEYS[2], ARGV[i], ARGV[i + 1])
                    redis.call('EXPIRE', KEYS[2], 300)
                end
                redis.call('RENAME', KEYS[2], KEYS[1])
                redis.call('PERSIST', KEYS[1])
            else
                redis.call('DEL', KEYS[1])
            end
            redis.call('PUBLISH', ARGV[1], 'reload')
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    private final RedissonClient redissonClient;

    public void replace(Supplier<List<RouteDto>> routeSupplier) {
        RLock lock = this.redissonClient.getLock(CacheConstants.ROUTE_KEY + ":publish_lock");
        try {
            if (!lock.tryLock(5, TimeUnit.SECONDS)) {
                throw new ServiceException("路由正在刷新，请稍后重试");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException("路由刷新已中断");
        }

        try {
            List<RouteDto> routes = routeSupplier.get();
            List<String> arguments = new ArrayList<>();
            arguments.add(CacheConstants.ROUTE_JVM_RELOAD_TOPIC);
            Set<String> routeIds = new HashSet<>();
            for (RouteDto route : routes) {
                if (StrUtil.isBlank(route.getRouteId()) || !routeIds.add(route.getRouteId())) {
                    throw new ServiceException("路由标识为空或重复");
                }
                if (StrUtil.isBlank(route.getUri()) || !URI.create(route.getUri()).isAbsolute()) {
                    throw new ServiceException("路由目标地址不合法");
                }
                JSONUtil.parseArray(StrUtil.blankToDefault(route.getPredicates(), "[]"));
                JSONUtil.parseArray(StrUtil.blankToDefault(route.getFilters(), "[]"));
                if (StrUtil.isNotBlank(route.getMetadata())) {
                    JSONUtil.parseObj(route.getMetadata());
                }
                arguments.add(route.getRouteId());
                arguments.add(JSONUtil.toJsonStr(route));
            }

            // 临时键和正式键使用相同的 Redis Cluster 槽。
            String temporaryKey = "{" + CacheConstants.ROUTE_KEY + "}:snapshot:" + UUID.randomUUID();
            this.redisTemplate.execute(REPLACE, List.of(CacheConstants.ROUTE_KEY, temporaryKey), arguments.toArray());
        } finally {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }
}
