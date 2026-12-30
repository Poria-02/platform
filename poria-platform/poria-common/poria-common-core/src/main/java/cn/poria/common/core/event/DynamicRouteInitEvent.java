package cn.poria.common.core.event;

import org.springframework.context.ApplicationEvent;

/**
 * 通知动态路由初始化监听器加载路由配置的 Spring 应用事件。
 *
 * @author zhangchunlei
 * @date 2023年03月01日 5:55 PM
 */
public class DynamicRouteInitEvent extends ApplicationEvent {

    public DynamicRouteInitEvent(Object source) {
        super(source);
    }
}
