package cn.poria.common.core.util;

import lombok.experimental.UtilityClass;
import org.springframework.core.BridgeMethodResolver;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.annotation.SynthesizingMethodParameter;
import org.springframework.web.method.HandlerMethod;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * 扩展 Spring 的类处理工具，提供方法参数信息和方法、类上的合并注解查询。
 */
@UtilityClass
public class ClassUtils extends org.springframework.util.ClassUtils {

    private final ParameterNameDiscoverer PARAMETER_NAME_DISCOVERER = new DefaultParameterNameDiscoverer();

    /** 获取构造器参数，并启用参数名解析。 */
    public MethodParameter getMethodParameter(Constructor<?> constructor, int parameterIndex) {
        MethodParameter parameter = new SynthesizingMethodParameter(constructor, parameterIndex);
        parameter.initParameterNameDiscovery(PARAMETER_NAME_DISCOVERER);
        return parameter;
    }

    /** 获取方法参数，并启用参数名解析。 */
    public MethodParameter getMethodParameter(Method method, int parameterIndex) {
        MethodParameter parameter = new SynthesizingMethodParameter(method, parameterIndex);
        parameter.initParameterNameDiscovery(PARAMETER_NAME_DISCOVERER);
        return parameter;
    }

    /** 泛型桥接方法先定位到实际方法，方法上的注解优先于声明类上的注解。 */
    public <A extends Annotation> A getAnnotation(Method method, Class<A> annotationType) {
        Method target = BridgeMethodResolver.findBridgedMethod(method);
        A annotation = AnnotatedElementUtils.findMergedAnnotation(target, annotationType);
        return annotation != null ? annotation
                : AnnotatedElementUtils.findMergedAnnotation(target.getDeclaringClass(), annotationType);
    }

    /** 优先读取接口方法上的注解，未声明时再查找控制器类上的组合注解。 */
    public <A extends Annotation> A getAnnotation(HandlerMethod handlerMethod, Class<A> annotationType) {
        A annotation = handlerMethod.getMethodAnnotation(annotationType);
        return annotation != null ? annotation
                : AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), annotationType);
    }
}
