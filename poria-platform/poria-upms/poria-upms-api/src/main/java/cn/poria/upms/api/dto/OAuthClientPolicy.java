package cn.poria.upms.api.dto;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Auth 注册客户端和 UPMS 保存配置共用的策略。授权方式控制应用如何换取令牌，
 * allowedLoginTypes 控制用户可以怎样登录，两个维度分别校验。所有时长单位为秒。
 */
public record OAuthClientPolicy(String clientType, Set<String> allowedLoginTypes, String loginPolicy,
        int maxSessions, boolean ssoEnabled, int idleTimeout,
        int maxSessionTime, boolean returnUserInfo) {

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    private static final Set<String> POLICIES = Set.of("MULTIPLE", "SINGLE", "SINGLE_CLIENT", "LIMITED");
    private static final Set<String> GRANTS = Set.of("authorization_code", "refresh_token", "client_credentials");
    private static final Pattern CLIENT_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,31}");
    private static final Pattern SCOPE = Pattern.compile("[A-Za-z0-9._:-]+");

    @JsonIgnore
    public boolean isPublicClient() {
        return "PUBLIC".equals(clientType);
    }

    /** 缺省为机密客户端，不开放任何登录渠道，不下发扩展用户资料。 */
    public static OAuthClientPolicy parse(String additionalInformation) {
        ObjectNode source = readObject(additionalInformation);
        String clientType = source.has("clientType") ? source.get("clientType").asText() : "CONFIDENTIAL";
        if (!Set.of("PUBLIC", "CONFIDENTIAL").contains(clientType)) {
            throw new ServiceException("客户端类型无效");
        }
        String loginPolicy = source.has("loginPolicy") ? source.get("loginPolicy").asText() : "MULTIPLE";
        if (!POLICIES.contains(loginPolicy)) {
            throw new ServiceException("登录策略无效");
        }
        Set<String> channels = new LinkedHashSet<>();
        JsonNode allowed = source.get("allowedLoginTypes");
        if (allowed != null) {
            if (!allowed.isArray()) {
                throw new ServiceException("登录渠道必须是数组");
            }
            for (JsonNode channel : allowed) {
                if (!channel.isTextual()
                        || !"ADMIN_PWD".equals(channel.textValue())
                        || !channels.add(channel.textValue())) {
                    throw new ServiceException("登录渠道未启用或重复");
                }
            }
        }
        int sessions = boundedInteger(source, "maxSessions", "最大会话数", 1, 1, 100);
        int idle = boundedInteger(source, "idleTimeout", "空闲超时", 1800, 60, 86400);
        int absolute = boundedInteger(source, "maxSessionTime", "最长登录时间", 28800, idle, 2592000);
        return new OAuthClientPolicy(clientType, Set.copyOf(channels), loginPolicy, sessions,
                flag(source, "ssoEnabled", true), idle, absolute, flag(source, "returnUserInfo", false));
    }

    /** 对数据库记录也执行相同的跨字段校验，防止绕过控制台写入的无效配置被注册。 */
    public static OAuthClientPolicy validate(SysOauthClientDetails client) {
        OAuthClientPolicy policy = parse(client.getAdditionalInformation());
        String id = client.getClientId();
        if (id == null || !CLIENT_ID.matcher(id).matches()
                || "cache".equalsIgnoreCase(id)
                || "page".equalsIgnoreCase(id)) {
            throw new ServiceException("客户端 ID 需以字母或数字开头，最多 32 位，可含点、横线和下划线，不能使用 cache 或 page");
        }
        Set<String> grants = entries(client.getAuthorizedGrantTypes(), "授权方式");
        if (!GRANTS.containsAll(grants)) {
            throw new ServiceException("授权方式未启用，请选择授权码或客户端凭证");
        }
        Set<String> scopes = entries(client.getScope(), "授权范围");
        if (scopes.stream().anyMatch(scope -> !SCOPE.matcher(scope).matches())) {
            throw new ServiceException("授权范围只允许英文字母、数字、点、冒号、横线和下划线");
        }
        if (scopes.contains("profile") && !scopes.contains("openid")) {
            throw new ServiceException("使用 profile 时需同时申请 openid");
        }
        if (policy.returnUserInfo() && !scopes.contains("server")) {
            throw new ServiceException("返回用户信息需允许 server 授权范围");
        }
        if (client.getAccessTokenValidity() != null && client.getAccessTokenValidity() <= 0
                || client.getRefreshTokenValidity() != null && client.getRefreshTokenValidity() <= 0) {
            throw new ServiceException("令牌有效期必须为正整数秒");
        }
        if (policy.isPublicClient() && !grants.equals(Set.of("authorization_code"))) {
            throw new ServiceException("公开客户端只允许授权码 + S256 PKCE");
        }
        if (grants.contains("client_credentials")) {
            if (grants.size() != 1 || scopes.contains("openid") || scopes.contains("profile")
                    || StrUtil.isNotBlank(client.getWebServerRedirectUri()) || !policy.allowedLoginTypes().isEmpty()
                    || policy.returnUserInfo() || "true".equals(client.getAutoapprove())) {
                throw new ServiceException("客户端凭证只能用于独立的服务身份，不能配置用户登录、回调或用户资料");
            }
        } else {
            if (!grants.contains("authorization_code") || policy.allowedLoginTypes().isEmpty()) {
                throw new ServiceException("授权码客户端必须选择授权码及可用登录渠道");
            }
            for (String redirect : entries(client.getWebServerRedirectUri(), "回调地址")) {
                validateRedirect(redirect);
            }
            if (!"true".equals(client.getAutoapprove()) && !"false".equals(client.getAutoapprove())) {
                throw new ServiceException("请明确选择是否自动授权");
            }
        }
        return policy;
    }

    /** 只允许管理表单写入策略字段，原记录中的其他扩展信息留在服务端，避免密钥等私有配置往返浏览器。 */
    public String mergeWith(String original) {
        ObjectNode source = readObject(original);
        source.setAll((ObjectNode) JSON.valueToTree(this));
        String result = source.toString();
        if (result.length() > 4096) {
            throw new ServiceException("客户端扩展配置超过 4096 个字符");
        }
        return result;
    }

    private static ObjectNode readObject(String value) {
        if (StrUtil.isBlank(value)) {
            return JSON.createObjectNode();
        }
        if (value.length() > 4096) {
            throw new ServiceException("客户端扩展配置超过 4096 个字符");
        }
        try {
            JsonNode node = JSON.readTree(value);
            if (node instanceof ObjectNode object) {
                return object;
            }
        } catch (JsonProcessingException e) {
            throw new ServiceException("客户端扩展配置格式有误，请检查 JSON 和重复字段");
        }
        throw new ServiceException("客户端扩展配置必须是 JSON 对象");
    }

    private static boolean flag(ObjectNode source, String key, boolean fallback) {
        JsonNode value = source.get(key);
        if (value == null) {
            return fallback;
        }
        if (!value.isBoolean()) {
            throw new ServiceException(key + " 必须为布尔值");
        }
        return value.booleanValue();
    }

    private static int boundedInteger(ObjectNode source, String key, String label, int fallback, int min, int max) {
        JsonNode value = source.get(key);
        if (value == null) {
            if (fallback < min) {
                throw new ServiceException(label + "不能短于空闲超时");
            }
            return fallback;
        }
        if (!value.isIntegralNumber() || !value.canConvertToInt() || value.intValue() < min || value.intValue() > max) {
            throw new ServiceException(label + "须为 " + min + " 至 " + max + " 之间的整数");
        }
        return value.intValue();
    }

    private static Set<String> entries(String csv, String label) {
        if (StrUtil.isBlank(csv) || csv.length() > 256) {
            throw new ServiceException(label + "不能为空且最多为 256 个字符");
        }
        Set<String> result = new LinkedHashSet<>();
        for (String entry : csv.split(",", -1)) {
            if (entry.isBlank() || !entry.equals(entry.strip()) || !result.add(entry)) {
                throw new ServiceException(label + "请用英文逗号分隔，不允许空项、首尾空格或重复项");
            }
        }
        return result;
    }

    private static void validateRedirect(String redirect) {
        URI uri;
        try {
            uri = URI.create(redirect);
        } catch (IllegalArgumentException e) {
            throw new ServiceException("回调地址格式无效");
        }
        String host = uri.getHost();
        boolean loopback = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host) || "[::1]".equals(host);
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        if (host == null || uri.getUserInfo() != null || uri.getFragment() != null || redirect.contains("*")
                || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getRawAuthority().endsWith(":")
                || !(https || (loopback && "http".equalsIgnoreCase(uri.getScheme())))) {
            throw new ServiceException("回调地址须为完整 HTTPS 地址，本机调试可用 HTTP。不能含通配符、账号、密码或片段");
        }
    }
}
