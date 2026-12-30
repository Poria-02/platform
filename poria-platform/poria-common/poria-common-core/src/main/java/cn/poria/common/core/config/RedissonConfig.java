package cn.poria.common.core.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.data.redis.RedisAutoConfiguration;
import org.springframework.boot.autoconfigure.data.redis.RedisConnectionDetails;
import org.springframework.context.annotation.Bean;
import org.springframework.util.Assert;

/**
 * 单机模式下与 Spring Data Redis 共用连接信息和逻辑库。
 */
@AutoConfiguration(after = RedisAutoConfiguration.class)
@ConditionalOnProperty(name = "spring.data.redis.host")
public class RedissonConfig {

    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    public RedissonClient redisson(RedisConnectionDetails connection) {
        RedisConnectionDetails.Standalone server = connection.getStandalone();
        Assert.state(server != null, "请配置单机 Redis 连接或提供自定义 RedissonClient");
        String scheme = server.getSslBundle() == null ? "redis://" : "rediss://";
        Config config = new Config();
        config.useSingleServer()
                .setAddress(scheme + server.getHost() + ":" + server.getPort())
                .setDatabase(server.getDatabase())
                .setUsername(connection.getUsername())
                .setPassword(connection.getPassword())
                .setConnectionPoolSize(16)
                .setConnectionMinimumIdleSize(4)
                .setSubscriptionConnectionPoolSize(8);
        return Redisson.create(config);
    }
}
