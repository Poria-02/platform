package cn.poria.upms.config;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.event.DynamicRouteInitEvent;
import cn.poria.upms.service.SysRouteConfService;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.event.TransactionalEventListener;

@RequiredArgsConstructor
@Configuration
@Slf4j
public class DynamicRouteInitRunner implements InitializingBean {

    @Resource
    private final SysRouteConfService routeConfService;

    private final RedisMessageListenerContainer listenerContainer;

    @Async
    @Order
    @EventListener({WebServerInitializedEvent.class})
    public void onWebServerInitialized() {
        this.initRoute();
    }

    @Async
    @Order
    @TransactionalEventListener(value = DynamicRouteInitEvent.class, fallbackExecution = true)
    public void initRoute() {
        this.routeConfService.refresh();
    }

    @Override
    public void afterPropertiesSet() {
        this.listenerContainer.addMessageListener((message, bytes) -> {
            log.warn("接收到重新Redis 重新加载路由事件");
            this.initRoute();
        }, new ChannelTopic(CacheConstants.ROUTE_REDIS_RELOAD_TOPIC));
    }
}
