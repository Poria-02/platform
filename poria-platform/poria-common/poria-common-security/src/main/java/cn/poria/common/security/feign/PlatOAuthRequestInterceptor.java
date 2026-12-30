package cn.poria.common.security.feign;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.util.WebUtils;
import feign.RequestInterceptor;
import feign.RequestTemplate;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.Map;

/**
 * 普通 Feign 请求透传当前用户的令牌，内部调用和已指定认证头的请求保持原样。
 *
 * @date 2022/5/29
 */
@RequiredArgsConstructor
public class PlatOAuthRequestInterceptor implements RequestInterceptor {

    private final BearerTokenResolver tokenResolver;

    @Override
    public void apply(RequestTemplate template) {
        Map<String, Collection<String>> headers = template.headers();
        Collection<String> from = headers.get(SecurityConstants.FROM);
        if (headers.containsKey(HttpHeaders.AUTHORIZATION)
                || (from != null && from.contains(SecurityConstants.FROM_IN))) {
            return;
        }

        HttpServletRequest request = WebUtils.getRequest();
        if (request == null) {
            return;
        }
        String token = tokenResolver.resolve(request);
        if (StringUtils.hasText(token)) {
            template.header(HttpHeaders.AUTHORIZATION, OAuth2AccessToken.TokenType.BEARER.getValue() + " " + token);
        }
    }
}
