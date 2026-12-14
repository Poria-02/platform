package cn.poria.auth.support.plat;

import cn.poria.auth.service.PlatRemoteRegisteredClientRepository;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.service.PlatUser;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpServletResponseWrapper;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 连接 Vue 登录页与标准授权端点。仅在校验回调、作用域和 S256 挑战后才允许跳转。
 * 浏览器已有登录时仍需校验 Redis 会话、来源客户端和目标渠道，授权码始终由 Spring 生成。
 */
@RequiredArgsConstructor
public class BrowserAuthorizationFilter extends OncePerRequestFilter {

    public static final String CONSENT = "/session/consent";
    private static final String RESUME = BrowserAuthorizationFilter.class.getName() + ".resume";

    private final RegisteredClientRepository clients;
    private final PlatRedisOAuth2AuthorizationService sessions;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().equals(request.getContextPath() + "/plat/authorize");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpSession session = request.getSession(false);
        Authentication identity = SecurityContextHolder.getContext().getAuthentication();
        PlatUser user = identity != null && identity.isAuthenticated() && identity.getPrincipal() instanceof PlatUser current
                && sessions.isSessionActive(current) ? current : null;
        String clientId = request.getParameter("client_id");
        String state = request.getParameter("state");
        RegisteredClient client = clients.findByClientId(clientId);
        if (client == null || !client.getAuthorizationGrantTypes().contains(AuthorizationGrantType.AUTHORIZATION_CODE)
                || state == null || state.isBlank() || state.length() > 512) {
            response.sendError(400);
            return;
        }
        OAuthClientPolicy policy = PlatRemoteRegisteredClientRepository.policy(client);
        if ("POST".equals(request.getMethod())) {
            // SAS 的协议端点默认豁免 CSRF，浏览器确认表单额外校验会话令牌和一次性 state。
            if (session == null || user == null || !policy.allowedLoginTypes().contains(user.getLoginType())
                    || request.getParameter("response_type") != null || !validCsrf(request)
                    || !BrowserAuthorization.confirm(session, client.getId(), state)) {
                response.sendError(403);
                return;
            }
            chain.doFilter(request, response);
            return;
        }
        if (!"GET".equals(request.getMethod()) || !validRequest(request, client)) {
            response.sendError(400);
            return;
        }

        boolean silent = "none".equals(request.getParameter("prompt"));
        boolean resumed = session != null && client.getId().equals(session.getAttribute(BrowserAuthorization.LOGIN_CLIENT))
                && request.getQueryString().equals(session.getAttribute(RESUME));
        if (resumed) {
            session.removeAttribute(RESUME);
        }
        boolean reusable = user != null && session != null && policy.allowedLoginTypes().contains(user.getLoginType())
                && (resumed || !"login".equals(request.getParameter("prompt")) && canReuse(session, client, policy, silent));
        if (reusable) {
            try {
                sessions.bindClient(user, client.getId(), policy.loginPolicy(), policy.maxSessions(),
                        policy.idleTimeout(), policy.maxSessionTime());
            } catch (OAuth2AuthenticationException expired) {
                // 并发退出或目标应用要求更短的会话有效期。
                reusable = false;
            }
        }
        if (!reusable) {
            if (silent) {
                errorRedirect(request, response, "login_required");
            } else {
                String flow = BrowserAuthorization.start(request.getSession(), client.getId(), state, request.getQueryString(), List.of());
                redirect(response, "/login?flow=" + flow);
            }
            return;
        }
        // 将框架的确认页跳转改为同源的 Vue 地址，避免网关转发后的内部地址或 state 出现在地址栏。
        chain.doFilter(request, new HttpServletResponseWrapper(response) {
            @Override
            public void sendRedirect(String location) throws IOException {
                URI uri = URI.create(location);
                if (!CONSENT.equals(uri.getPath()) || location.startsWith(request.getParameter("redirect_uri") + "?")) {
                    super.sendRedirect(location);
                    return;
                }
                if (silent) {
                    errorRedirect(request, response, "consent_required");
                    return;
                }
                var parameters = UriComponentsBuilder.fromUri(uri).build(true).getQueryParams();
                String confirmation = URLDecoder.decode(Objects.requireNonNull(parameters.getFirst("state")), StandardCharsets.UTF_8);
                String scope = URLDecoder.decode(Objects.requireNonNull(parameters.getFirst("scope")), StandardCharsets.UTF_8);
                List<String> scopes = Arrays.stream(scope.split(" ")).filter(item -> !"openid".equals(item)).toList();
                String flow = BrowserAuthorization.start(session, client.getId(), confirmation, null, scopes);
                redirect(response, "/oauth/consent?flow=" + flow);
            }
        });
    }

    public static void resume(HttpSession session, BrowserAuthorization flow) {
        session.setAttribute(BrowserAuthorization.LOGIN_CLIENT, flow.registrationId());
        session.setAttribute(RESUME, flow.query());
    }

    private boolean canReuse(HttpSession session, RegisteredClient client, OAuthClientPolicy policy, boolean silent) {
        String original = (String) session.getAttribute(BrowserAuthorization.LOGIN_CLIENT);
        if (client.getId().equals(original)) {
            return silent || policy.ssoEnabled();
        }
        RegisteredClient source = original == null ? null : clients.findById(original);
        return policy.ssoEnabled() && source != null && PlatRemoteRegisteredClientRepository.policy(source).ssoEnabled();
    }

    private boolean validRequest(HttpServletRequest request, RegisteredClient client) {
        String challenge = request.getParameter("code_challenge");
        String scope = request.getParameter("scope");
        String prompt = request.getParameter("prompt");
        return request.getQueryString() != null && request.getQueryString().length() <= 4096
                && request.getParameterMap().values().stream().allMatch(values -> values.length == 1)
                && "code".equals(request.getParameter("response_type"))
                && client.getRedirectUris().contains(request.getParameter("redirect_uri"))
                && "S256".equals(request.getParameter("code_challenge_method"))
                && challenge != null && challenge.matches("[A-Za-z0-9_-]{43}")
                && (prompt == null || Set.of("none", "login").contains(prompt))
                && scope != null && !scope.isBlank() && client.getScopes().containsAll(Arrays.asList(scope.split(" ")));
    }

    private boolean validCsrf(HttpServletRequest request) {
        CsrfToken csrf = new HttpSessionCsrfTokenRepository().loadToken(request);
        return csrf != null && csrf.getToken().equals(new XorCsrfTokenRequestAttributeHandler().resolveCsrfTokenValue(request, csrf));
    }

    private void errorRedirect(HttpServletRequest request, HttpServletResponse response, String error) {
        String url = UriComponentsBuilder.fromUriString(request.getParameter("redirect_uri"))
                .queryParam("error", error).queryParam("state", "{state}").encode()
                .buildAndExpand(request.getParameter("state")).toUriString();
        redirect(response, url);
    }

    private void redirect(HttpServletResponse response, String url) {
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader("Location", url);
    }
}
