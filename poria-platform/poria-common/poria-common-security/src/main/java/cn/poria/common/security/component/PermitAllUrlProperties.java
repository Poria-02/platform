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

import cn.poria.common.security.annotation.Inner;
import jakarta.annotation.Resource;
import lombok.Getter;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 合并配置、默认路径和 @Inner 接口。资源服务和令牌解析共用同一组匹配规则。
 *
 * @date 2020-03-11
 */
@ConfigurationProperties(prefix = "security.oauth2.ignore")
public class PermitAllUrlProperties implements InitializingBean {

    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{(.*?)}");
    private static final List<String> DEFAULT_URLS = List.of(
            "/actuator/**", "/error", "/swagger-ui/**", "/v3/api-docs", "/plat/login");

    @Resource(name = "requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Getter
    private List<String> urls = new ArrayList<>();

    @Getter
    private RequestMatcher requestMatcher = request -> false;

    public void setUrls(List<String> urls) {
        this.urls = urls;
        PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
        List<RequestMatcher> matchers = urls.stream().<RequestMatcher>map(paths::matcher).toList();
        this.requestMatcher = matchers.isEmpty() ? request -> false : new OrRequestMatcher(matchers);
    }

    @Override
    public void afterPropertiesSet() {
        Set<String> paths = new LinkedHashSet<>(urls);
        paths.addAll(DEFAULT_URLS);
        handlerMapping.getHandlerMethods().forEach((mapping, handler) -> {
            if (AnnotationUtils.findAnnotation(handler.getMethod(), Inner.class) != null
                    || AnnotationUtils.findAnnotation(handler.getBeanType(), Inner.class) != null) {
                for (String path : mapping.getPatternValues()) {
                    paths.add(PATH_VARIABLE.matcher(path).replaceAll("*"));
                }
            }
        });
        setUrls(new ArrayList<>(paths));
    }
}
