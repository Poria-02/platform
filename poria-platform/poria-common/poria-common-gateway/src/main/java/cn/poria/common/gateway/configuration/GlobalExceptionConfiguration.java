package cn.poria.common.gateway.configuration;

import cn.poria.common.core.util.R;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 统一处理网关异常，保留 ResponseStatusException 的状态码，其他异常返回 500。
 *
 * @date 2020/5/23
 */
@Slf4j
@Order(-2)
@Configuration(proxyBeanMethods = false)
@RequiredArgsConstructor
public class GlobalExceptionConfiguration implements ErrorWebExceptionHandler {

    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        ServerHttpResponse response = exchange.getResponse();

        if (response.isCommitted()) {
            return Mono.error(ex);
        }

        // 错误响应会替换原始正文，原来的长度不再适用。
        response.getHeaders().remove(HttpHeaders.CONTENT_LENGTH);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        response.setStatusCode(ex instanceof ResponseStatusException statusException
                ? statusException.getStatusCode() : HttpStatus.INTERNAL_SERVER_ERROR);

        return response.writeWith(Mono.fromSupplier(() -> {
            DataBufferFactory bufferFactory = response.bufferFactory();
            try {
                log.error("网关请求异常，路径={}，原因={}", exchange.getRequest().getPath(), ex.getMessage(), ex);
                return bufferFactory.wrap(objectMapper.writeValueAsBytes(R.failed(ex.getMessage())));
            } catch (JsonProcessingException e) {
                log.warn("Error writing response", e);
                return bufferFactory.wrap(new byte[0]);
            }
        }));
    }
}
