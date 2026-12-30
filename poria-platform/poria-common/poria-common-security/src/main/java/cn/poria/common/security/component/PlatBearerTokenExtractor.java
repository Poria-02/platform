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

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.util.StringUtils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 公开路径跳过令牌解析。其余请求从认证头或 GET 参数读取令牌，拒绝重复提交。
 *
 * @author caiqy
 * @date 2020.05.15
 */
@RequiredArgsConstructor
public class PlatBearerTokenExtractor implements BearerTokenResolver {

    private static final Pattern BEARER = Pattern.compile("^Bearer (?<token>[a-zA-Z0-9-:._~+/]+=*)$",
            Pattern.CASE_INSENSITIVE);

    private final PermitAllUrlProperties urlProperties;

    @Override
    public String resolve(HttpServletRequest request) {
        if (urlProperties.getRequestMatcher().matches(request)) {
            return null;
        }

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String token = null;
        if (StringUtils.startsWithIgnoreCase(header, "bearer")) {
            Matcher matcher = BEARER.matcher(header);
            if (!matcher.matches()) {
                throw new OAuth2AuthenticationException(BearerTokenErrors.invalidToken("Bearer token is malformed"));
            }
            token = matcher.group("token");
        }

        // POST 表单只检查重复来源，不接受表单参数作为登录凭证。
        boolean query = HttpMethod.GET.matches(request.getMethod());
        boolean form = HttpMethod.POST.matches(request.getMethod())
                && MediaType.APPLICATION_FORM_URLENCODED_VALUE.equals(request.getContentType());
        if (!query && !form) {
            return token;
        }
        String[] values = request.getParameterValues(OAuth2ParameterNames.ACCESS_TOKEN);
        if (values == null || values.length == 0) {
            return token;
        }
        if (token != null || values.length > 1) {
            throw new OAuth2AuthenticationException(
                    BearerTokenErrors.invalidRequest("Found multiple bearer tokens in the request"));
        }
        return query ? values[0] : null;
    }
}
