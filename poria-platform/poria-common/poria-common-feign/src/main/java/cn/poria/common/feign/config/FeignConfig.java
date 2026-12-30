package cn.poria.common.feign.config;

import feign.Client;
import feign.okhttp.OkHttpClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.cloud.openfeign.FeignAutoConfiguration;
import org.springframework.context.annotation.Bean;

/** 复用已有 Feign 客户端，未配置时使用项目默认的 OkHttp。 */
@AutoConfiguration(after = FeignAutoConfiguration.class)
public class FeignConfig {

    @Bean
    @ConditionalOnMissingBean(Client.class)
    public Client feignClient(ObjectProvider<okhttp3.OkHttpClient> clients) {
        return new OkHttpClient(clients.getIfAvailable(okhttp3.OkHttpClient::new));
    }
}
