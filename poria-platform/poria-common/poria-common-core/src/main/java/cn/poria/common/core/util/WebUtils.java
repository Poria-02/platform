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

package cn.poria.common.core.util;

import cn.hutool.core.codec.Base64;
import cn.poria.common.core.exception.CheckedException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.experimental.UtilityClass;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/** 提供请求上下文、Cookie、客户端标识和响应体注解相关操作。 */
@UtilityClass
public class WebUtils extends org.springframework.web.util.WebUtils {

    private final String BASIC_PREFIX = "Basic ";

    /** 方法或控制器声明了 @ResponseBody 时直接写入响应体。 */
    public boolean isBody(HandlerMethod handlerMethod) {
        return ClassUtils.getAnnotation(handlerMethod, ResponseBody.class) != null;
    }

    /** 从当前请求中读取 Cookie。 */
    public String getCookieVal(String name) {
        HttpServletRequest request = getRequest();
        Assert.notNull(request, "request from RequestContextHolder is null");
        return getCookieVal(request, name);
    }

    public String getCookieVal(HttpServletRequest request, String name) {
        Cookie cookie = getCookie(request, name);
        return cookie != null ? cookie.getValue() : null;
    }

    public void removeCookie(HttpServletResponse response, String key) {
        setCookie(response, key, null, 0);
    }

    /** Cookie 对整个站点生效，有效期单位为秒。 */
    public void setCookie(HttpServletResponse response, String name, String value, int maxAgeInSeconds) {
        Cookie cookie = new Cookie(name, value);
        cookie.setPath("/");
        cookie.setMaxAge(maxAgeInSeconds);
        cookie.setHttpOnly(true);
        response.addCookie(cookie);
    }

    /** 当前线程没有绑定 Servlet 请求时返回 null。 */
    public HttpServletRequest getRequest() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        return attributes instanceof ServletRequestAttributes servlet ? servlet.getRequest() : null;
    }

    /** 获取当前 Servlet 请求关联的响应。 */
    public HttpServletResponse getResponse() {
        ServletRequestAttributes attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return Objects.requireNonNull(attributes).getResponse();
    }

    public String getClientId(ServerHttpRequest request) {
        return parseClientId(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
    }

    public String getClientId() {
        HttpServletRequest request = getRequest();
        return request == null ? null : parseClientId(request.getHeader(HttpHeaders.AUTHORIZATION));
    }

    /** Basic 凭据以第一个冒号分隔，只读取客户端标识。 */
    private String parseClientId(String header) {
        if (header == null || !header.startsWith(BASIC_PREFIX)) {
            throw new CheckedException("请求头中client信息为空");
        }
        String credentials;
        try {
            credentials = Base64.decodeStr(header.substring(BASIC_PREFIX.length()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new CheckedException("Failed to decode basic authentication token");
        }

        int separator = credentials.indexOf(':');
        if (separator < 0) {
            throw new CheckedException("Invalid basic authentication token");
        }
        return credentials.substring(0, separator);
    }
}
