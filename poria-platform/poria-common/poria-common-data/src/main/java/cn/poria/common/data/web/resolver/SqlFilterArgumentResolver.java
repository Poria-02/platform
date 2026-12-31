package cn.poria.common.data.web.resolver;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.core.MethodParameter;
import org.springframework.validation.BindException;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * 将请求中的分页和排序参数绑定到 MyBatis-Plus Page。
 */
public class SqlFilterArgumentResolver implements HandlerMethodArgumentResolver {

    // 只接受列名或表别名限定的列名，例如 update_time、u.update_time。
    private static final Pattern SORT_COLUMN = Pattern.compile("[a-zA-Z_][a-zA-Z0-9_]*(?:\\.[a-zA-Z_][a-zA-Z0-9_]*)?");

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.getParameterType() == Page.class;
    }

    @Override
    public Page<?> resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
            NativeWebRequest webRequest, WebDataBinderFactory binderFactory) throws BindException {
        Page<?> page = new Page<>();
        String current = webRequest.getParameter("current");
        String size = webRequest.getParameter("size");
        try {
            if (StrUtil.isNotBlank(current)) {
                page.setCurrent(Long.parseLong(current));
            }
            if (StrUtil.isNotBlank(size)) {
                page.setSize(Long.parseLong(size));
            }
        } catch (NumberFormatException e) {
            throw invalidPage(page);
        }
        // 页码和条数都能解析为 long 时，分页偏移量仍可能溢出。
        if (page.getCurrent() < 1 || page.getSize() < 1 || page.getCurrent() - 1 > Long.MAX_VALUE / page.getSize()) {
            throw invalidPage(page);
        }

        page.addOrder(OrderItem.ascs(filterColumns(webRequest.getParameterValues("ascs"))));
        page.addOrder(OrderItem.descs(filterColumns(webRequest.getParameterValues("descs"))));
        return page;
    }

    private BindException invalidPage(Page<?> page) {
        BindException error = new BindException(page, "page");
        error.reject("page.invalid", "页码和每页条数必须是有效范围内的正整数");
        return error;
    }

    private String[] filterColumns(String[] columns) {
        if (columns == null) {
            return new String[0];
        }
        return Arrays.stream(columns)
                .filter(column -> SORT_COLUMN.matcher(column).matches())
                .toArray(String[]::new);
    }
}
