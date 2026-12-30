package cn.poria.auth.utils;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * OAuth 客户端认证异常。
 *
 * @author lengleng
 */
public class OAuthClientException extends OAuth2AuthenticationException {

    public OAuthClientException(String msg) {
        super(new OAuth2Error(msg), msg);
    }

    public OAuthClientException(String msg, Throwable cause) {
        super(new OAuth2Error(msg), cause);
    }
}
