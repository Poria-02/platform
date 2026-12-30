package cn.poria.common.data.web.filter;

import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.data.handler.SourceContextHolder;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.GenericFilterBean;

import java.io.IOException;

/**
 * 保存请求来源供 MyBatis 填充，避免请求异常时来源残留在线程中。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SourceContextHolderFilter extends GenericFilterBean {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;
        try {
            SourceContextHolder.setSource(httpRequest.getHeader(CommonConstants.SOURCE));
            chain.doFilter(request, response);
        } finally {
            SourceContextHolder.clear();
        }
    }
}
