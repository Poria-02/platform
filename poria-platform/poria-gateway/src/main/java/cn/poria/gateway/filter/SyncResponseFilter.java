package cn.poria.gateway.filter;


import cn.hutool.crypto.symmetric.AES;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Publisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.filter.factory.rewrite.CachedBodyOutputMessage;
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
import org.springframework.web.reactive.function.BodyInserter;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Objects;
import java.util.function.BiFunction;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.ORIGINAL_RESPONSE_CONTENT_TYPE_ATTR;


@Slf4j
@Component
public class SyncResponseFilter implements GlobalFilter, Ordered {

    @Value("${sync-encrypt-key}")
    private String key;


    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        log.debug("key===={}", key);

        String isEncrypt = exchange.getRequest().getHeaders().getFirst("isEncrypt");
        if ("true".equals(isEncrypt)) {

            return chain.filter(exchange.mutate().response(decorate(exchange)).build());
        } else {

            return chain.filter(exchange);
        }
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
                String originalResponseContentType = exchange
                        .getAttribute(ORIGINAL_RESPONSE_CONTENT_TYPE_ATTR);
                HttpHeaders httpHeaders = new HttpHeaders();
                httpHeaders.add(HttpHeaders.CONTENT_TYPE,
                        originalResponseContentType);
                ClientResponse clientResponse = ClientResponse
                        .create(Objects.requireNonNull(exchange.getResponse().getStatusCode()))
                        .headers(headers -> headers.putAll(httpHeaders))
                        .body(Flux.from(body)).build();
                //修改body
                Mono<String> modifiedBody = modifyBody().apply(exchange, clientResponse.bodyToMono(String.class));
                BodyInserter bodyInserter = BodyInserters.fromPublisher(modifiedBody,
                        String.class);
                HttpHeaders headers = getDelegate().getHeaders();
                headers.remove(HttpHeaders.CONTENT_LENGTH);
                headers.remove(HttpHeaders.TRANSFER_ENCODING);
                CachedBodyOutputMessage outputMessage = new CachedBodyOutputMessage(exchange, headers);
                return bodyInserter.insert(outputMessage, new BodyInserterContext())
                        .then(Mono.defer(() -> getDelegate().writeWith(outputMessage.getBody())));
            }

            /**
             * 修改body
             * @return apply 返回Mono<String>，数据是修改后的body
             */
            private BiFunction<ServerWebExchange, Mono<String>, Mono<String>> modifyBody() {
                return (exchange, json) -> json.map(value -> encryptAes(value, new AES(key.getBytes())));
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

    //加密
    public String encryptAes(String content, AES aes) {
        return aes.encryptBase64(content);
    }
}
