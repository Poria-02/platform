package cn.poria.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.factory.rewrite.CachedBodyOutputMessage;
import org.springframework.cloud.gateway.support.BodyInserterContext;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * 使用重新编码后的正文字节数构造下游请求。
 */
final class RewrittenBodyRequest extends ServerHttpRequestDecorator {

    private final CachedBodyOutputMessage outputMessage;

    private RewrittenBodyRequest(ServerHttpRequest request, CachedBodyOutputMessage outputMessage) {
        super(request.mutate().headers(headers -> {
            headers.remove(HttpHeaders.CONTENT_LENGTH);
            headers.remove(HttpHeaders.TRANSFER_ENCODING);
            long length = outputMessage.getHeaders().getContentLength();
            if (length >= 0) {
                headers.setContentLength(length);
            }
        }).build());
        this.outputMessage = outputMessage;
    }

    /**
     * 登录表单和同步请求共用正文写入逻辑，编码完成后再转发。
     */
    static Mono<Void> forward(ServerWebExchange exchange, GatewayFilterChain chain, Mono<String> body,
                              MediaType contentType) {
        ServerHttpRequest request = exchange.getRequest();
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(request.getHeaders());
        headers.remove(HttpHeaders.CONTENT_LENGTH);
        headers.setContentType(contentType);

        CachedBodyOutputMessage output = new CachedBodyOutputMessage(exchange, headers);
        return BodyInserters.fromPublisher(body, String.class).insert(output, new BodyInserterContext())
                .then(Mono.defer(() -> {
                    ServerHttpRequest rewritten = new RewrittenBodyRequest(request, output);
                    return chain.filter(exchange.mutate().request(rewritten).build());
                }));
    }

    @Override
    public Flux<DataBuffer> getBody() {
        return outputMessage.getBody();
    }
}
