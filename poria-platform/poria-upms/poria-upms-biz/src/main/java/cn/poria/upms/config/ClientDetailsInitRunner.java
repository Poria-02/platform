package cn.poria.upms.config;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.upms.service.SysOauthClientDetailsService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@RequiredArgsConstructor
@Service
@Slf4j
public class ClientDetailsInitRunner implements InitializingBean {

    @Resource
    private final SysOauthClientDetailsService clientDetailsService;

    private final RedisMessageListenerContainer listenerContainer;

    private final RedisTemplate<String, Object> redisTemplate;

    @Async
    @Order
    @EventListener({WebServerInitializedEvent.class})
    public void onWebServerInitialized() {
        this.initClientDetails();
    }

    @Async
    @Order
    @TransactionalEventListener({ClientDetailsInitEvent.class})
    public void initClientDetails() {
        log.debug("初始化客户端信息开始 ");
        this.clientDetailsService.list().stream()
                .filter((client) -> StrUtil.isNotBlank(client.getAdditionalInformation()))
                .forEach((client) -> {
                    String key = String.format("%s:%s", CacheConstants.CLIENT_FLAG, client.getClientId());
                    this.redisTemplate.opsForValue().set(key, client.getAdditionalInformation());
                    log.debug("初始化客户端信息结束 ");
                });
    }

    @Override
    public void afterPropertiesSet() throws Exception {
        this.listenerContainer.addMessageListener((message, bytes) -> {
            log.warn("接收到重新Redis 重新加载客户端配置事件");
            this.initClientDetails();
        }, new ChannelTopic(CacheConstants.CLIENT_REDIS_RELOAD_TOPIC));
    }

    public static class ClientDetailsInitEvent extends ApplicationEvent {

        public ClientDetailsInitEvent(Object source) {
            super(source);
        }
    }
}
