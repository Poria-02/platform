package cn.poria.common.log.filter;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** 未启用 SkyWalking 时，透传请求的追踪 ID 并写入日志上下文。 */
@Slf4j
@Component
@ConditionalOnBooleanProperty(name = "sw.enabled", havingValue = false)
public class TraceIdFilter implements Filter {

    private static final String TRACE_HEADER = "X-Trace-ID";
    private static final String TRACE_KEY = "tid";

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        String traceId = ((HttpServletRequest) request).getHeader(TRACE_HEADER);
        if (StrUtil.isBlank(traceId)) {
            traceId = IdUtil.randomUUID();
            log.info("生成请求追踪 ID {}", traceId);
        }

        String previous = MDC.get(TRACE_KEY);
        MDC.put(TRACE_KEY, traceId);
        try {
            ((HttpServletResponse) response).setHeader(TRACE_HEADER, traceId);
            chain.doFilter(request, response);
        } finally {
            if (previous == null) {
                MDC.remove(TRACE_KEY);
            } else {
                MDC.put(TRACE_KEY, previous);
            }
        }
    }
}
