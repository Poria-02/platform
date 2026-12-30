package cn.poria.gateway.filter;

import cn.hutool.crypto.symmetric.AES;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Publisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.BodyInserterContext;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.ORIGINAL_RESPONSE_CONTENT_TYPE_ATTR;

/**
 * 对开启同步加密的请求，将响应正文整体加密后写回。
 */
@Slf4j
@Component
public class SyncResponseFilter implements GlobalFilter, Ordered {

    @Value("${sync-encrypt-key}")
    private String key;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        log.debug("key===={}", key);

        if (!"true".equals(exchange.getRequest().getHeaders().getFirst("isEncrypt"))) {
            return chain.filter(exchange);
        }
        return chain.filter(exchange.mutate().response(decorate(exchange)).build());
    }

    private ServerHttpResponse decorate(ServerWebExchange exchange) {
        ServerHttpResponse response = exchange.getResponse();
        response.beforeCommit(() -> {
            HttpStatusCode status = response.getStatusCode();
            // 这些响应没有实体可供重新编码，不能沿用原表示的长度。
            boolean bodylessStatus = status != null && (status.is1xxInformational()
                    || status.isSameCodeAs(HttpStatus.NO_CONTENT) || status.isSameCodeAs(HttpStatus.NOT_MODIFIED));
            if (HttpMethod.HEAD.equals(exchange.getRequest().getMethod()) || bodylessStatus) {
                response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
                response.getHeaders().remove(HttpHeaders.TRANSFER_ENCODING);
            }
            return Mono.empty();
        });
        return new ServerHttpResponseDecorator(response) {
            @Override
            public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
                log.info("body----{}", body);
                HttpHeaders headers = getHeaders();
                HttpStatusCode status = getStatusCode();
                ClientResponse.Builder original = ClientResponse.create(status == null ? HttpStatus.OK : status);
                String contentType = exchange.getAttributeOrDefault(ORIGINAL_RESPONSE_CONTENT_TYPE_ATTR,
                        headers.getFirst(HttpHeaders.CONTENT_TYPE));
                if (contentType != null) {
                    original.header(HttpHeaders.CONTENT_TYPE, contentType);
                }

                Mono<String> encrypted = original.body(Flux.from(body)).build().bodyToMono(String.class)
                        .map(content -> encryptAes(content, new AES(key.getBytes())));
                headers.remove(HttpHeaders.CONTENT_LENGTH);
                headers.remove(HttpHeaders.TRANSFER_ENCODING);
                return BodyInserters.fromPublisher(encrypted, String.class)
                        .insert(getDelegate(), new BodyInserterContext());
            }

            @Override
            public Mono<Void> writeAndFlushWith(
                    Publisher<? extends Publisher<? extends DataBuffer>> body) {
                return writeWith(Flux.from(body).flatMapSequential(p -> p));
            }
        };
    }

    @Override
    public int getOrder() {
        return -2;
    }

    public String encryptAes(String content, AES aes) {
        return aes.encryptBase64(content);
    }
}
