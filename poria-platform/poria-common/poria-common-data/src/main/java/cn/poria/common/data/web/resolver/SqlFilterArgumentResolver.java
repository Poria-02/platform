package cn.poria.common.data.web.resolver;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.exception.CheckedException;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Arrays;

/**
 * 将请求中的分页和排序参数绑定到 MyBatis-Plus Page。
 */
public class SqlFilterArgumentResolver implements HandlerMethodArgumentResolver {

    private static final String[] KEYWORDS = {"master", "truncate", "insert", "select", "delete", "update", "declare",
            "alter", "drop", "sleep", "extractvalue", "concat"};

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == Page.class;
    }

    @Override
    public Page<?> resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
                                   NativeWebRequest webRequest, WebDataBinderFactory binderFactory) {
        Page<?> page = new Page<>();
        String current = webRequest.getParameter("current");
        if (StrUtil.isNotBlank(current)) {
            long pageNumber = Long.parseLong(current);
            if (pageNumber < 0) {
                throw new CheckedException("current page error");
            }
            page.setCurrent(pageNumber);
        }

        String size = webRequest.getParameter("size");
        if (StrUtil.isNotBlank(size)) {
            page.setSize(Long.parseLong(size));
        }

        page.addOrder(OrderItem.ascs(filterColumns(webRequest.getParameterValues("ascs"))));
        page.addOrder(OrderItem.descs(filterColumns(webRequest.getParameterValues("descs"))));
        return page;
    }

    private String[] filterColumns(String[] columns) {
        if (columns == null) {
            return new String[0];
        }
        return Arrays.stream(columns)
                .filter(column -> !StrUtil.containsAnyIgnoreCase(column, KEYWORDS))
                .toArray(String[]::new);
    }
}
