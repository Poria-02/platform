package cn.poria.auth.endpoint;

import cn.poria.auth.service.PlatRemoteRegisteredClientRepository;
import cn.poria.auth.support.plat.BrowserAuthorization;
import cn.poria.auth.support.plat.BrowserAuthorizationFilter;
import cn.poria.auth.support.plat.PlatUserServiceContext;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatLoginModel;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.service.PlatUser;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 认证中心的同源浏览器会话接口。渠道验证成功后建立 HttpOnly 会话，浏览器回到授权端点继续申请授权码。
 */
@RestController
@RequestMapping("/session")
@RequiredArgsConstructor
public class BrowserSessionEndpoint {

    private static final String LOGOUT_COOKIE = "PORIA_LOGOUT";

    @Value("${server.servlet.session.cookie.secure:false}")
    private boolean secureCookie;

    private static final String EXPIRED = "授权请求已失效，请重新登录";

    private final RegisteredClientRepository clients;
    private final PlatUserServiceContext channels;
    private final PlatRedisOAuth2AuthorizationService sessions;
    private final SecurityContextRepository contexts;

    @GetMapping("/context")
    @Operation(summary = "读取本次登录或授权确认所需的公开信息")
    public R<Map<String, Object>> context(@RequestParam(required = false) String flow, HttpSession session, CsrfToken csrf) {
        Map<String, Object> data = new HashMap<>();
        data.put("csrfToken", csrf.getToken());
        if (flow == null) {
            return R.ok(data);
        }
        BrowserAuthorization pending = BrowserAuthorization.get(session, flow);
        RegisteredClient client = pending == null ? null : clients.findById(pending.registrationId());
        if (client == null) {
            return R.failed(EXPIRED);
        }
        OAuthClientPolicy policy = PlatRemoteRegisteredClientRepository.policy(client);
        data.put("clientId", client.getClientId());
        data.put("state", pending.state());
        data.put("scopes", pending.scopes());
        data.put("authorizeQuery", pending.query());
        data.put("allowedLoginTypes", policy.allowedLoginTypes());
        data.put("idleTimeoutSeconds", policy.idleTimeout());
        return R.ok(data);
    }

    @PostMapping("/login")
    @Operation(summary = "校验渠道凭据并建立浏览器会话")
    public R<Boolean> login(@RequestBody PlatLoginModel model,
                            @CookieValue(name = LOGOUT_COOKIE, required = false) String logoutCookie,
                            HttpServletRequest request, HttpServletResponse response) {
        HttpSession session = request.getSession();
        BrowserAuthorization pending = BrowserAuthorization.get(session, model.getFlow());
        if (pending == null || pending.query() == null) {
            return R.failed(EXPIRED);
        }
        RegisteredClient client = clients.findById(pending.registrationId());
        if (client == null) {
            return R.failed(EXPIRED);
        }
        OAuthClientPolicy policy = PlatRemoteRegisteredClientRepository.policy(client);
        PlatUser user;
        try {
            user = channels.authenticate(model, policy);
        } catch (CredentialsExpiredException exception) {
            return R.restResult(null, 602, exception.getMessage());
        } catch (AuthenticationException exception) {
            return R.restResult(null, 401, exception.getMessage());
        }
        if (!pending.consume(session, model.getFlow())) {
            return R.failed(EXPIRED);
        }
        // 浏览器切换账号时沿用此退出凭据。它只允许注销，不能用于登录、换码或访问业务接口。
        boolean issueCookie = logoutCookie == null || !logoutCookie.matches("[0-9a-f]{64}");
        if (issueCookie) {
            logoutCookie = (UUID.randomUUID().toString() + UUID.randomUUID()).replace("-", "");
        }
        try {
            sessions.registerSession(user, client.getId(), policy.loginPolicy(), policy.maxSessions(),
                    policy.idleTimeout(), policy.maxSessionTime(), logoutCookie);
        } catch (AuthenticationException expired) {
            return R.restResult(null, 401, EXPIRED);
        }
        if (issueCookie) {
            // 不指定 Path，浏览器按登录请求路径限定在同一 /session 目录，兼容网关前缀。
            ResponseCookie cookie = ResponseCookie.from(LOGOUT_COOKIE, logoutCookie)
                    .httpOnly(true).secure(secureCookie || request.isSecure()).sameSite("Strict").build();
            response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        }
        request.changeSessionId();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
        session.setMaxInactiveInterval(policy.maxSessionTime());
        BrowserAuthorizationFilter.resume(session, pending);
        return R.ok(true);
    }

    @PostMapping("/activity")
    @Operation(summary = "用户操作后更新空闲时间，静默换码不延长空闲时间")
    public R<Boolean> activity(@RequestHeader(value = "Authorization", required = false) String bearer,
                               Authentication identity) {
        PlatUser owner = owner(bearer);
        if (owner == null || identity == null || !(identity.getPrincipal() instanceof PlatUser current)
                || current.getSessionId() == null || !current.getSessionId().equals(owner.getSessionId())) {
            return R.restResult(false, 401, EXPIRED);
        }
        sessions.touchSession(owner);
        return R.ok(true);
    }

    @PostMapping("/logout")
    @Operation(summary = "注销当前浏览器及其关联的应用授权")
    public R<Boolean> logout(@RequestHeader(value = "Authorization", required = false) String bearer,
                             @RequestHeader(value = "X-Expected-Session-Id", required = false) String expected,
                             @CookieValue(name = LOGOUT_COOKIE, required = false) String logoutCookie,
                             Authentication identity, HttpSession session) {
        PlatUser owner = owner(bearer);
        PlatUser current = identity != null && identity.getPrincipal() instanceof PlatUser user ? user : null;
        String target = expected;
        if (target == null) {
            target = owner != null ? owner.getSessionId() : current == null ? null : current.getSessionId();
        }
        if (target != null) {
            if (owner != null && target.equals(owner.getSessionId())) {
                sessions.revokeSession(owner);
            } else if (current != null && target.equals(current.getSessionId())) {
                sessions.revokeSession(current);
            } else if (!sessions.retryLogout(target, logoutCookie)) {
                return R.ok(false);
            }
        }
        // 旧请求重试不能清除后来登录的账号及其浏览器会话。
        if (current == null || target == null || target.equals(current.getSessionId())) {
            SecurityContextHolder.clearContext();
            session.invalidate();
        }
        return R.ok(true);
    }

    private PlatUser owner(String bearer) {
        if (bearer == null || !bearer.startsWith("Bearer ") || bearer.length() <= 7) {
            return null;
        }
        OAuth2Authorization grant = sessions.findByToken(bearer.substring(7), OAuth2TokenType.ACCESS_TOKEN);
        if (grant != null && grant.getAccessToken() != null && grant.getAccessToken().isActive()
                && grant.getAttribute(Principal.class.getName()) instanceof Authentication identity
                && identity.getPrincipal() instanceof PlatUser user) {
            return user;
        }
        return null;
    }
}
