package cn.poria.auth.core;

import cn.poria.common.core.constant.SecurityConstants;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenClaimsContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;

/** 只写入非敏感的客户端标识，用户对象由授权记录单独保存。 */
public class CustomeOAuth2TokenCustomizer implements OAuth2TokenCustomizer<OAuth2TokenClaimsContext> {

    @Override
    public void customize(OAuth2TokenClaimsContext context) {
        context.getClaims().claim(SecurityConstants.CLIENT_ID, context.getRegisteredClient().getClientId());
    }
}
