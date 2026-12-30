package cn.poria.gateway.filter;

import cn.hutool.core.util.CharsetUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.symmetric.AES;
import cn.hutool.http.HttpUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.codec.ServerCodecConfigurer;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.LocalDateTime;

/**
 * 按 isEncrypt 请求头解密同步请求，转发前更新正文长度。
 */
@Slf4j
@Component
public class SyncRequestFilter implements GlobalFilter, Ordered {

    @Value("${sync-encrypt-key}")
    private String key;

    @Autowired
    private ServerCodecConfigurer codecConfigurer;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        log.debug("请求开始---》{}", LocalDateTime.now());
        ServerHttpRequest request = exchange.getRequest();
        if (!"true".equals(request.getHeaders().getFirst("isEncrypt"))) {
            log.debug("请求结束---》{}", LocalDateTime.now());
            return chain.filter(exchange);
        }

        Mono<String> body = ServerRequest.create(exchange, codecConfigurer.getReaders())
                .bodyToMono(String.class)
                .filter(StrUtil::isNotEmpty)
                .map(content -> decryptAes(content, new AES(key.getBytes())));
        return RewrittenBodyRequest.forward(exchange, chain, body, request.getHeaders().getContentType());
    }

    public String decryptAes(String content, AES aes) {
        log.info("param==={}", content);
        if (log.isInfoEnabled()) {
            log.info("map===>{}", HttpUtil.decodeParamMap(content, CharsetUtil.CHARSET_UTF_8));
        }
        String decrypted = new String(aes.decrypt(content));
        log.info("req===>{}", decrypted);
        return decrypted;
    }

    @Override
    public int getOrder() {
        return -3;
    }
}
