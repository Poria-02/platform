package cn.poria.common.excel.aop;

import cn.poria.common.excel.annotation.ResponseExcel;
import cn.poria.common.excel.processor.NameProcessor;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * 在导出方法执行前计算文件名，并将结果保存到当前请求供写出处理器使用。
 *
 * @date 2020/3/29
 */
@Aspect
@RequiredArgsConstructor
public class DynamicNameAspect {

    public static final String EXCEL_NAME_KEY = "__EXCEL_NAME_KEY__";

    private final NameProcessor processor;

    @Before("@annotation(excel)")
    public void around(JoinPoint point, ResponseExcel excel) {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null || !StringUtils.hasText(excel.name())) {
            return;
        }
        MethodSignature signature = (MethodSignature) point.getSignature();
        String name = processor.doDetermineName(point.getArgs(), signature.getMethod(), excel.name());
        attributes.setAttribute(EXCEL_NAME_KEY, name, RequestAttributes.SCOPE_REQUEST);
    }
}
