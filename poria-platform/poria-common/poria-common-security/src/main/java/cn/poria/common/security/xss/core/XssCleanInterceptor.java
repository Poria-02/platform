package cn.poria.common.security.xss.core;

import cn.poria.common.security.xss.config.MicaXssProperties;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.PropertyAccessorUtils;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.PathMatcher;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.AsyncHandlerInterceptor;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * xss 处理拦截器
 *
 * @author L.cm
 */
@RequiredArgsConstructor
public class XssCleanInterceptor implements AsyncHandlerInterceptor {

    private final PathMatcher matcher = new AntPathMatcher();
    private final MicaXssProperties xssProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response,
            Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }

        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean included = xssProperties.getPathPatterns().isEmpty()
                || xssProperties.getPathPatterns().stream().anyMatch(pattern -> matcher.match(pattern, path));
        if (!xssProperties.isEnabled() || !included
                || xssProperties.getPathExcludePatterns().stream().anyMatch(pattern -> matcher.match(pattern, path))) {
            XssHolder.setIgnore(new XssIgnoreVo());
            return true;
        }

        // 方法上的字段规则优先于类上的规则。
        XssCleanIgnore ignore = handlerMethod.getMethodAnnotation(XssCleanIgnore.class);
        if (ignore == null) {
            ignore = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), XssCleanIgnore.class);
        }
        if (ignore == null) {
            return true;
        }

        String[] fields = ignore.value();
        if (fields.length == 0) {
            XssHolder.setIgnore(new XssIgnoreVo());
            return true;
        }

        // JSON 按字段名匹配，表单还要注册诸如 profile.content 的完整属性路径。
        Set<String> paths = new LinkedHashSet<>(Arrays.asList(fields));
        for (String parameter : request.getParameterMap().keySet()) {
            int dot = PropertyAccessorUtils.getLastNestedPropertySeparatorIndex(parameter);
            if (dot < 0) {
                continue;
            }
            String field = PropertyAccessorUtils.getPropertyName(parameter.substring(dot + 1));
            if (paths.contains(field)) {
                paths.add(parameter);
            }
        }
        XssHolder.setIgnore(new XssIgnoreVo(paths.toArray(String[]::new)));
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
            Object handler, Exception ex) throws Exception {
        XssHolder.remove();
    }

    @Override
    public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response,
            Object handler) throws Exception {
        XssHolder.remove();
    }
}
