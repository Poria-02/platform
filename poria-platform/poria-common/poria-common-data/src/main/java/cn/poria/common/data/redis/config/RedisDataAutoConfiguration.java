package cn.poria.common.data.redis.config;

import cn.poria.common.data.redis.cache.RedisAutoCacheManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheAutoConfiguration;
import org.springframework.boot.autoconfigure.cache.CacheManagerCustomizer;
import org.springframework.boot.autoconfigure.cache.CacheManagerCustomizers;
import org.springframework.boot.autoconfigure.cache.CacheProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import org.springframework.data.redis.serializer.RedisSerializer;

/**
 * Redis 连接工厂就绪后，装配缓存管理器和业务共用的消息监听容器。
 */
@AutoConfiguration(after = RedisAutoConfiguration.class, before = CacheAutoConfiguration.class)
@ConditionalOnClass(RedisConnectionFactory.class)
@ConditionalOnSingleCandidate(RedisConnectionFactory.class)
@EnableConfigurationProperties(CacheProperties.class)
@EnableCaching
public class RedisDataAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CacheManagerCustomizers cacheManagerCustomizers(ObjectProvider<CacheManagerCustomizer<?>> customizers) {
        return new CacheManagerCustomizers(customizers.orderedStream().toList());
    }

    @Bean("cacheResolver")
    @Primary
    @ConditionalOnMissingBean(value = CacheManager.class, name = "cacheResolver")
    public RedisAutoCacheManager redisCacheManager(RedisConnectionFactory connectionFactory, CacheProperties properties,
            ObjectProvider<RedisCacheConfiguration> configurations, CacheManagerCustomizers customizers) {
        RedisCacheConfiguration defaults = configurations.getIfAvailable(
                () -> cacheConfiguration(properties.getRedis()));
        RedisCacheWriter writer = RedisCacheWriter.nonLockingRedisCacheWriter(connectionFactory);
        String[] cacheNames = properties.getCacheNames().toArray(String[]::new);
        return customizers.customize(new RedisAutoCacheManager(writer, defaults, cacheNames));
    }

    private RedisCacheConfiguration cacheConfiguration(CacheProperties.Redis properties) {
        RedisCacheConfiguration config = RedisCacheConfiguration.defaultCacheConfig()
                .serializeValuesWith(SerializationPair.fromSerializer(RedisSerializer.java()));
        if (properties.getTimeToLive() != null) {
            config = config.entryTtl(properties.getTimeToLive());
        }
        if (properties.getKeyPrefix() != null) {
            config = config.prefixCacheNameWith(properties.getKeyPrefix());
        }
        if (!properties.isCacheNullValues()) {
            config = config.disableCachingNullValues();
        }
        if (!properties.isUseKeyPrefix()) {
            config = config.disableKeyPrefix();
        }
        return config;
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnMissingClass("cn.poria.common.event.config.EventAutoConfiguration")
    public RedisMessageListenerContainer redisContainer(RedisConnectionFactory connectionFactory) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        return container;
    }
}
