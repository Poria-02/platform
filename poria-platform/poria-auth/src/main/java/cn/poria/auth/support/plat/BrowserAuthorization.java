package cn.poria.auth.support.plat;

import jakarta.servlet.http.HttpSession;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 认证中心保存的短期授权上下文。登录页和授权确认页只用随机 flow 定位当前浏览器中的请求。
 * 每个标签页的请求独立过期，认证成功时只能恢复一次。
 */
public record BrowserAuthorization(String registrationId, String state, String query,
        List<String> scopes, Instant expiresAt) {

    public static final String LOGIN_CLIENT = BrowserAuthorization.class.getName() + ".client";
    private static final String FLOWS = BrowserAuthorization.class.getName();

    public static String start(HttpSession session, String registrationId, String state,
            String query, List<String> scopes) {
        String flow = UUID.randomUUID().toString();
        synchronized (session) {
            Map<String, BrowserAuthorization> flows = active(session);
            if (flows.size() >= 10) {
                flows.remove(flows.keySet().iterator().next());
            }
            flows.put(flow, new BrowserAuthorization(registrationId, state, query, scopes,
                    Instant.now().plusSeconds(300)));
        }
        return flow;
    }

    public static BrowserAuthorization get(HttpSession session, String flow) {
        synchronized (session) {
            return active(session).get(flow);
        }
    }

    public boolean consume(HttpSession session, String flow) {
        synchronized (session) {
            return active(session).remove(flow, this);
        }
    }

    /** 确认表单仅接受授权服务器为当前会话生成的 state，拒绝跨标签页替换客户端。 */
    public static boolean confirm(HttpSession session, String registrationId, String state) {
        synchronized (session) {
            return active(session).values().removeIf(value -> value.query() == null
                    && value.state().equals(state) && value.registrationId().equals(registrationId));
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, BrowserAuthorization> active(HttpSession session) {
        Map<String, BrowserAuthorization> flows = (Map<String, BrowserAuthorization>) session.getAttribute(FLOWS);
        if (flows == null) {
            flows = new LinkedHashMap<>();
            session.setAttribute(FLOWS, flows);
        }
        Instant now = Instant.now();
        flows.values().removeIf(flow -> !flow.expiresAt().isAfter(now));
        return flows;
    }
}
