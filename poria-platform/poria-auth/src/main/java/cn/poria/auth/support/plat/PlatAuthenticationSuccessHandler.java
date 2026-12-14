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

package cn.poria.auth.support.plat;

import cn.poria.auth.service.PlatRemoteRegisteredClientRepository;
import cn.poria.common.security.service.PlatUser;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.endpoint.OAuth2AccessTokenResponse;
import org.springframework.security.oauth2.core.http.converter.OAuth2AccessTokenResponseHttpMessageConverter;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AccessTokenAuthenticationToken;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.Principal;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 在标准令牌响应上按客户端策略附加管理台用户摘要。服务身份和未申请 server 的应用不会获得用户权限。
 */
@Component
@RequiredArgsConstructor
public class PlatAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final OAuth2AuthorizationService authorizations;
    private final OAuth2AccessTokenResponseHttpMessageConverter converter = new OAuth2AccessTokenResponseHttpMessageConverter();

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        OAuth2AccessTokenAuthenticationToken result = (OAuth2AccessTokenAuthenticationToken) authentication;
        OAuth2AccessToken token = result.getAccessToken();
        OAuth2AccessTokenResponse.Builder builder = OAuth2AccessTokenResponse.withToken(token.getTokenValue())
                .tokenType(token.getTokenType()).scopes(token.getScopes())
                .expiresIn(Duration.between(token.getIssuedAt(), token.getExpiresAt()).getSeconds());
        if (result.getRefreshToken() != null) {
            builder.refreshToken(result.getRefreshToken().getTokenValue());
        }
        Map<String, Object> extra = new HashMap<>(result.getAdditionalParameters());
        OAuthClientPolicy policy = PlatRemoteRegisteredClientRepository.policy(result.getRegisteredClient());
        if (policy.returnUserInfo() && token.getScopes().contains("server")) {
            OAuth2Authorization grant = authorizations.findByToken(token.getTokenValue(), OAuth2TokenType.ACCESS_TOKEN);
            if (grant != null && grant.getAttribute(Principal.class.getName()) instanceof Authentication identity
                    && identity.getPrincipal() instanceof PlatUser user) {
                List<String> permissions = user.getAuthorities().stream().map(GrantedAuthority::getAuthority).toList();
                extra.put("user_info", new UserSummary(user.getId(), user.getOrgId(), user.getName(), user.getName(),
                        user.getAvatar(), user.getRoles(), permissions, user.getLoginType(), user.getSessionId(),
                        policy.idleTimeout(), grant.getId()));
            }
        }
        converter.write(builder.additionalParameters(extra).build(), null, new ServletServerHttpResponse(response));
    }

    /** 登录响应白名单，禁止直接序列化包含密码版本、冻结状态和手机号的 PlatUser。 */
    private record UserSummary(String id, Long orgId, String username, String name, String avatar, Set<String> roles,
                               List<String> authorities, String loginType, String sessionId, int idleTimeoutSeconds,
                               String authorizationId) {
    }
}
