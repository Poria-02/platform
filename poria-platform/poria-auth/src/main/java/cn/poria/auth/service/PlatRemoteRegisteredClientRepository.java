package cn.poria.auth.service;

import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.feign.RemoteClientDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.OAuth2TokenFormat;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.util.Objects;

/**
 * 直接从 UPMS 读取注册快照，避免并发旧查询回填过期配置。OAuth 请求仍使用公开的客户端 ID，
 * 授权服务器内部使用带版本的注册 ID，防止旧授权在密钥轮换或重新注册后继续生效。
 */
@RequiredArgsConstructor
public class PlatRemoteRegisteredClientRepository implements RegisteredClientRepository {

    private static final String POLICY = "poria.login-policy";
    private final RemoteClientDetailsService clients;

    @Override
    public void save(RegisteredClient client) {
        // 仓库只读。密钥及散列策略由 UPMS 统一管理，不在认证请求中回写。
    }

    @Override
    public RegisteredClient findById(String id) {
        if (!StringUtils.hasText(id)) {
            return null;
        }
        RegisteredClient client = findByClientId(PlatRedisOAuth2AuthorizationService.publicClientId(id));
        return client != null && client.getId().equals(id) ? client : null;
    }

    @Override
    public RegisteredClient findByClientId(String clientId) {
        if (clientId == null || !clientId.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}")) {
            return null;
        }
        R<SysOauthClientDetails> result = clients.getClientDetailsById(clientId);
        if (result == null || !result.isSuccess() || result.getData() == null
                || !clientId.equals(result.getData().getClientId())
                || !StringUtils.hasText(result.getData().getClientVersion())) {
            return null;
        }
        SysOauthClientDetails client = result.getData();
        try {
            OAuthClientPolicy policy = OAuthClientPolicy.validate(client);
            String registrationId = PlatRedisOAuth2AuthorizationService.registrationId(
                    clientId, client.getClientVersion());
            RegisteredClient.Builder builder = RegisteredClient.withId(registrationId).clientId(clientId);
            if (policy.isPublicClient()) {
                builder.clientAuthenticationMethod(ClientAuthenticationMethod.NONE);
            } else {
                String secret = client.getClientSecret();
                if (secret == null || !secret.startsWith("{bcrypt}")) {
                    return null;
                }
                builder.clientSecret(secret)
                        .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC);
            }
            for (String grant : client.getAuthorizedGrantTypes().split(",")) {
                builder.authorizationGrantType(new AuthorizationGrantType(grant));
            }
            builder.scopes(scopes -> scopes.addAll(StringUtils.commaDelimitedListToSet(client.getScope())));
            if (StringUtils.hasText(client.getWebServerRedirectUri())) {
                builder.redirectUris(uris ->
                        uris.addAll(StringUtils.commaDelimitedListToSet(client.getWebServerRedirectUri())));
            }
            return builder.clientSettings(ClientSettings.builder()
                            .setting(POLICY, policy.mergeWith(null))
                            .requireProofKey(true)
                            .requireAuthorizationConsent(!Boolean.parseBoolean(client.getAutoapprove()))
                            .build())
                    .tokenSettings(TokenSettings.builder()
                            .accessTokenFormat(OAuth2TokenFormat.REFERENCE)
                            .authorizationCodeTimeToLive(Duration.ofSeconds(60))
                            .accessTokenTimeToLive(Duration.ofSeconds(
                                    Objects.requireNonNullElse(client.getAccessTokenValidity(), 900)))
                            .refreshTokenTimeToLive(Duration.ofSeconds(
                                    Objects.requireNonNullElse(client.getRefreshTokenValidity(), 604800)))
                            .reuseRefreshTokens(false)
                            .build())
                    .build();
        } catch (ServiceException | IllegalArgumentException exception) {
            // 未迁移的旧授权方式或非法配置不能成为可登录的客户端。
            return null;
        }
    }

    public static OAuthClientPolicy policy(RegisteredClient client) {
        return OAuthClientPolicy.parse(client.getClientSettings().getSetting(POLICY));
    }
}
