package cn.poria.auth.handler;

import cn.hutool.http.HttpUtil;
import cn.poria.common.core.util.WebUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.SneakyThrows;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;

import java.nio.charset.Charset;

/** 表单认证失败时将错误信息编码后带回登录页。 */
@Slf4j
public class FormAuthenticationFailureHandler implements AuthenticationFailureHandler {

    @Override
    @SneakyThrows
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException exception) {
        log.debug("表单登录失败:{}", exception.getLocalizedMessage());
        WebUtils.getResponse().sendRedirect(String.format("/token/login?error=%s",
                HttpUtil.encodeParams(exception.getMessage(), Charset.defaultCharset())));
    }
}