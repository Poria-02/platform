package cn.poria.auth.utils;

import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

/**
 * OAuth 授权范围异常。
 *
 * @author jumuning
 */
public class ScopeException extends OAuth2AuthenticationException {

    public ScopeException(String msg) {
        super(new OAuth2Error(msg), msg);
    }

    public ScopeException(String msg, Throwable cause) {
        super(new OAuth2Error(msg), cause);
    }
}
