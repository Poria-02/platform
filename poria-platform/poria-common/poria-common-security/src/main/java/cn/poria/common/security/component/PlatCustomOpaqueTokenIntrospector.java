package cn.poria.common.security.component;

import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.StandardClaimNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.resource.BearerTokenErrors;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

import java.util.Map;
import java.util.Set;

/**
 * 访问令牌内省。业务资源服务要求用户明确授权 server，OIDC UserInfo 只恢复用户标识，
 * 客户端凭证只携带服务获得的 scope，不继承用户的业务权限。
 */
public class PlatCustomOpaqueTokenIntrospector implements OpaqueTokenIntrospector {

    private final OAuth2AuthorizationService authorizationService;
    private final boolean userInfo;

    public PlatCustomOpaqueTokenIntrospector(OAuth2AuthorizationService authorizationService) {
        this(authorizationService, false);
    }

    private PlatCustomOpaqueTokenIntrospector(OAuth2AuthorizationService authorizationService, boolean userInfo) {
        this.authorizationService = authorizationService;
        this.userInfo = userInfo;
    }

    /** 仅供认证中心的 UserInfo 端点使用，返回的主体不具备管理台权限。 */
    public static PlatCustomOpaqueTokenIntrospector forUserInfo(OAuth2AuthorizationService authorizationService) {
        return new PlatCustomOpaqueTokenIntrospector(authorizationService, true);
    }

    @Override
    public OAuth2AuthenticatedPrincipal introspect(String token) {
        OAuth2Authorization authorization = authorizationService.findByToken(token, OAuth2TokenType.ACCESS_TOKEN);
        OAuth2Authorization.Token<OAuth2AccessToken> accessToken =
                authorization == null ? null : authorization.getAccessToken();
        if (accessToken == null || !accessToken.isActive() || !accessToken.getToken().getTokenValue().equals(token)) {
            throw new InvalidBearerTokenException("令牌无效或已过期");
        }

        Set<String> granted = accessToken.getToken().getScopes();
        if (!userInfo && AuthorizationGrantType.CLIENT_CREDENTIALS.equals(authorization.getAuthorizationGrantType())) {
            String[] scopes = granted.stream().map(scope -> "SCOPE_" + scope).toArray(String[]::new);
            return new PlatClientCredentialsOAuth2AuthenticatedPrincipal(
                    Map.of(OAuth2ParameterNames.CLIENT_ID, authorization.getPrincipalName()),
                    AuthorityUtils.createAuthorityList(scopes), authorization.getPrincipalName());
        }

        PlatUser user = SecurityUtils.getLoginUser(authorization);
        if (user == null) {
            throw new InvalidBearerTokenException("令牌缺少登录身份");
        }
        String required = userInfo ? OidcScopes.OPENID : "server";
        if (!granted.contains(required)) {
            throw new OAuth2AuthenticationException(BearerTokenErrors.insufficientScope(
                    "Missing required scope: " + required, required));
        }
        if (userInfo) {
            return new DefaultOAuth2AuthenticatedPrincipal(authorization.getPrincipalName(),
                    Map.of(StandardClaimNames.SUB, authorization.getPrincipalName()), AuthorityUtils.NO_AUTHORITIES);
        }
        return user;
    }
}
