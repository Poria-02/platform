package cn.poria.common.data.redis.cache;

import org.springframework.boot.convert.DurationStyle;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.lang.Nullable;

import java.time.Duration;
import java.time.temporal.ChronoUnit;

/**
 * 缓存名可带过期时间，例如 dict#30m。未指定单位时按秒计算。
 */
public class RedisAutoCacheManager extends RedisCacheManager {

    public RedisAutoCacheManager(RedisCacheWriter cacheWriter, RedisCacheConfiguration defaults, String... cacheNames) {
        super(cacheWriter, defaults, cacheNames);
    }

    @Override
    protected RedisCache createRedisCache(String name, @Nullable RedisCacheConfiguration cacheConfig) {
        String[] parts = name.split("#");
        if (parts.length < 2) {
            return super.createRedisCache(name, cacheConfig);
        }
        if (cacheConfig != null) {
            Duration ttl = DurationStyle.detectAndParse(parts[1], ChronoUnit.SECONDS);
            cacheConfig = cacheConfig.entryTtl(ttl);
        }
        return super.createRedisCache(parts[0], cacheConfig);
    }
}
