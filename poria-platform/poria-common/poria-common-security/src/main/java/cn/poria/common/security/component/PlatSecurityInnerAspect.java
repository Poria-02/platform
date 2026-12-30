/*
 * Copyright (c) 2020 pig4cloud Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.poria.common.security.component;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.annotation.Inner;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotationUtils;

import java.lang.reflect.Method;

/**
 * 校验内部请求来源，方法上的 {@code @Inner} 配置优先于类上的配置。
 *
 * @date 2022-06-04
 */
@Slf4j
@Aspect
@RequiredArgsConstructor
public class PlatSecurityInnerAspect implements Ordered {

    private final HttpServletRequest request;

    @Before("@annotation(cn.poria.common.security.annotation.Inner) || @within(cn.poria.common.security.annotation.Inner)")
    public void checkSource(JoinPoint point) {
        Class<?> type = point.getTarget().getClass();
        Method method = AopUtils.getMostSpecificMethod(((MethodSignature) point.getSignature()).getMethod(), type);
        Inner inner = AnnotationUtils.findAnnotation(method, Inner.class);
        if (inner == null) {
            inner = AnnotationUtils.findAnnotation(type, Inner.class);
        }
        if (inner != null && inner.value()
                && !SecurityConstants.FROM_IN.equals(request.getHeader(SecurityConstants.FROM))) {
            log.warn("访问接口 {} 没有权限", method.getName());
            throw new ServiceException("无权限访问");
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
