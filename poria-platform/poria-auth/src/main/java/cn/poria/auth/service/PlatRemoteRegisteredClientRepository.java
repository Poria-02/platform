package cn.poria.auth.service;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import cn.poria.upms.api.feign.RemoteClientDetailsService;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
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
 * 从 UPMS 加载客户端，按管理界面相同的规则校验配置。公开客户端只使用 PKCE，机密客户端单独校验密钥。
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
        return findByClientId(id);
    }

    @Override
    @Cacheable(value = CacheConstants.CLIENT_DETAILS_KEY, key = "#clientId", condition = "#clientId != null", unless = "#result == null")
    public RegisteredClient findByClientId(String clientId) {
        if (clientId == null || !clientId.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,31}")) {
            return null;
        }
        R<SysOauthClientDetails> result = clients.getClientDetailsById(clientId);
        if (result == null || result.getCode() != CommonConstants.SUCCESS || result.getData() == null
                || !clientId.equals(result.getData().getClientId())) {
            return null;
        }
        SysOauthClientDetails client = result.getData();
        try {
            OAuthClientPolicy policy = OAuthClientPolicy.validate(client);
            RegisteredClient.Builder builder = RegisteredClient.withId(clientId).clientId(clientId);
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
                builder.redirectUris(uris -> uris.addAll(StringUtils.commaDelimitedListToSet(client.getWebServerRedirectUri())));
            }
            return builder.clientSettings(ClientSettings.builder().setting(POLICY, policy.mergeWith(null))
                            .requireProofKey(true)
                            .requireAuthorizationConsent(!Boolean.parseBoolean(client.getAutoapprove())).build())
                    .tokenSettings(TokenSettings.builder().accessTokenFormat(OAuth2TokenFormat.REFERENCE)
                            .authorizationCodeTimeToLive(Duration.ofSeconds(60))
                            .accessTokenTimeToLive(Duration.ofSeconds(Objects.requireNonNullElse(client.getAccessTokenValidity(), 900)))
                            .refreshTokenTimeToLive(Duration.ofSeconds(Objects.requireNonNullElse(client.getRefreshTokenValidity(), 604800)))
                            .reuseRefreshTokens(false).build()).build();
        } catch (ServiceException | IllegalArgumentException exception) {
            // 未迁移的旧授权方式或非法配置不能成为可登录的客户端。
            return null;
        }
    }

    public static OAuthClientPolicy policy(RegisteredClient client) {
        return OAuthClientPolicy.parse(client.getClientSettings().getSetting(POLICY));
    }
}
