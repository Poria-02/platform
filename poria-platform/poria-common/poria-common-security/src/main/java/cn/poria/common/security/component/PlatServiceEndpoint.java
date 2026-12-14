package cn.poria.common.security.component;

import org.springframework.http.HttpMethod;
import org.springframework.security.core.Authentication;
import org.springframework.util.Assert;

/**
 * 资源服务可为独立的机器接口注册此 Bean，例如 GET /integration/status 要求 status.read。
 * 按 HTTP 方法和路径匹配，只有获得指定 scope 的客户端凭证才能访问该接口。
 */
public record PlatServiceEndpoint(HttpMethod method, String path, String scope) {

    public PlatServiceEndpoint {
        Assert.notNull(method, "服务接口需要指定 HTTP 方法");
        Assert.hasText(path, "服务接口路径不能为空");
        Assert.hasText(scope, "服务接口需要指定授权范围");
    }

    public boolean allows(Authentication authentication) {
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof PlatClientCredentialsOAuth2AuthenticatedPrincipal
                && authentication.getAuthorities().stream()
                .anyMatch(authority -> ("SCOPE_" + scope).equals(authority.getAuthority()));
    }
}
