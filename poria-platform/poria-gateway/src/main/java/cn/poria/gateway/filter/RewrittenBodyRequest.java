package cn.poria.gateway.filter;

import org.springframework.cloud.gateway.filter.factory.rewrite.CachedBodyOutputMessage;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import reactor.core.publisher.Flux;

/**
 * 使用重新编码后的正文字节数构造下游请求。
 */
final class RewrittenBodyRequest extends ServerHttpRequestDecorator {

    private final CachedBodyOutputMessage outputMessage;

    RewrittenBodyRequest(ServerHttpRequest request, CachedBodyOutputMessage outputMessage) {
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

    @Override
    public Flux<DataBuffer> getBody() {
        return outputMessage.getBody();
    }
}
