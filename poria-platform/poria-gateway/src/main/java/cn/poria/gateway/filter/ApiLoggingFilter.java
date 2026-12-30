package cn.poria.gateway.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.concurrent.TimeUnit;

/**
 * 记录网关请求完成、异常或取消时的处理耗时。
 *
 * @author zhangran
 * @date 2021/7/13
 */
@Slf4j
@Component
public class ApiLoggingFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!log.isDebugEnabled()) {
            return chain.filter(exchange);
        }

        long start = System.nanoTime();
        return chain.filter(exchange).doFinally(signal -> {
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
            ServerHttpRequest request = exchange.getRequest();
            HttpStatusCode status = exchange.getResponse().getStatusCode();
            // 授权请求的查询参数可能包含临时凭据，只记录路径。
            log.debug("方法={}，主机={}，路径={}，来源IP={}，状态码={}，结束信号={}，耗时={}ms",
                    request.getMethod(), request.getURI().getHost(), request.getURI().getRawPath(),
                    request.getHeaders().getFirst("X-Real-IP"), status == null ? "-" : status.value(), signal, elapsed);
        });
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
