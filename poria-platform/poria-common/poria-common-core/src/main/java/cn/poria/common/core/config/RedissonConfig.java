package cn.poria.common.core.config;

import lombok.Setter;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * 根据 Redis 连接配置创建 Redisson 客户端，供分布式锁等组件使用。
 */
@Setter
@Configuration
@ConfigurationProperties(prefix="spring.data.redis")
@ConditionalOnProperty(name = "spring.data.redis.host")
public class RedissonConfig {

    private String host;

    private String port;

    private String password;

    @Bean
    public RedissonClient redisson() throws IOException {

		Config config = new Config();
		String address = "redis://" + host + ":" + port;
		config.useSingleServer()
				.setAddress(address)
                .setPassword(password)
                .setConnectionPoolSize(16).setConnectionMinimumIdleSize(4).setSubscriptionConnectionPoolSize(8);
		RedissonClient redisson = Redisson.create(config);
		return redisson;
    }
}
