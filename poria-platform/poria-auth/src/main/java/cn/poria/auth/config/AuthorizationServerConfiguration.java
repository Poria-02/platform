/*
 * Copyright (c) 2020 pig4cloud Authors. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cn.poria.auth.config;

import cn.poria.auth.core.CustomeOAuth2TokenCustomizer;
import cn.poria.auth.service.PlatRemoteRegisteredClientRepository;
import cn.poria.auth.support.plat.BrowserAuthorizationFilter;
import cn.poria.auth.support.plat.PlatAuthenticationSuccessHandler;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.security.component.AuthConfigProperties;
import cn.poria.common.security.component.PlatCustomOpaqueTokenIntrospector;
import cn.poria.common.security.service.PlatSessionRegistry;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.feign.RemoteClientDetailsService;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.token.*;
import org.springframework.security.oauth2.server.resource.authentication.OpaqueTokenAuthenticationProvider;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.context.SecurityContextRepository;

import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

/**
 * 分离 OAuth/OIDC 协议端点与渠道登录接口。授权码、S256 校验、刷新和服务凭证由 Spring 处理，
 * 平台负责浏览器登录、会话策略和可选的用户摘要。
 */
@Slf4j
@Configuration
@EnableConfigurationProperties(AuthConfigProperties.class)
public class AuthorizationServerConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    public SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http,
            PlatAuthenticationSuccessHandler success, RegisteredClientRepository clients,
            PlatSessionRegistry sessions, OAuth2AuthorizationService authorizations,
            SecurityContextRepository contexts) throws Exception {
        OAuth2AuthorizationServerConfigurer server = OAuth2AuthorizationServerConfigurer.authorizationServer();
        return http.securityMatcher(server.getEndpointsMatcher())
                .securityContext(context -> context.securityContextRepository(contexts))
                .requestCache(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.frameOptions(frame -> frame.sameOrigin()))
                .addFilterAfter(new BrowserAuthorizationFilter(clients, sessions), SecurityContextHolderFilter.class)
                .with(server, config -> config
                        .authorizationService(authorizations)
                        .authorizationEndpoint(endpoint -> endpoint.consentPage(BrowserAuthorizationFilter.CONSENT))
                        .tokenEndpoint(endpoint -> endpoint.accessTokenResponseHandler(success))
                        .oidc(oidc -> oidc.userInfoEndpoint(endpoint -> endpoint
                                .userInfoMapper(context -> userInfo(context.getAuthorization())))))
                // OIDC 会自动注册 JWT 配置。替换其 Bearer 认证管理器，UserInfo 只接受平台访问令牌。
                .oauth2ResourceServer(resource -> resource.jwt(jwt -> jwt.authenticationManager(new ProviderManager(
                        new OpaqueTokenAuthenticationProvider(
                                PlatCustomOpaqueTokenIntrospector.forUserInfo(authorizations))))))
                .authorizeHttpRequests(requests -> requests.anyRequest().authenticated())
                .build();
    }

    @Bean
    public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http,
            SecurityContextRepository contexts) throws Exception {
        return http.securityContext(context -> context.securityContextRepository(contexts))
                .requestCache(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/session/**", "/error", "/actuator/health").permitAll()
                        .requestMatchers("/token/**").access((auth, request) -> new AuthorizationDecision(
                                SecurityConstants.FROM_IN.equals(
                                        request.getRequest().getHeader(SecurityConstants.FROM))))
                        .anyRequest().denyAll())
                .csrf(csrf -> csrf.ignoringRequestMatchers("/session/activity", "/token/**"))
                .build();
    }

    @Bean
    public SecurityContextRepository browserContexts() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public RegisteredClientRepository registeredClientRepository(RemoteClientDetailsService clients) {
        return new PlatRemoteRegisteredClientRepository(clients);
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(@Value("${auth.issuer}") String issuer) {
        return AuthorizationServerSettings.builder().issuer(issuer)
                .tokenEndpoint("/plat/login").authorizationEndpoint("/plat/authorize").build();
    }

    @Bean
    public OAuth2TokenGenerator<?> tokenGenerator(JWKSource<SecurityContext> keys) {
        OAuth2AccessTokenGenerator access = new OAuth2AccessTokenGenerator();
        access.setAccessTokenCustomizer(new CustomeOAuth2TokenCustomizer());
        return new DelegatingOAuth2TokenGenerator(access, new OAuth2RefreshTokenGenerator(),
                new JwtGenerator(new NimbusJwtEncoder(keys)));
    }

    /** 测试环境可以生成临时签名密钥。部署时提供固定的 Base64 PKCS#8 RSA 私钥以保持 ID Token 跨重启有效。 */
    @Bean
    public JWKSource<SecurityContext> signingKeys(@Value("${auth.signing-key:}") String encoded) throws Exception {
        KeyFactory rsa = KeyFactory.getInstance("RSA");
        RSAPrivateCrtKey secret;
        if (encoded.isBlank()) {
            log.warn("未设置 OIDC 签名密钥，本次启动使用临时密钥");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            secret = (RSAPrivateCrtKey) generator.generateKeyPair().getPrivate();
        } else {
            secret = (RSAPrivateCrtKey) rsa.generatePrivate(
                    new PKCS8EncodedKeySpec(Base64.getDecoder().decode(encoded)));
            if (secret.getModulus().bitLength() < 2048) {
                throw new IllegalArgumentException("OIDC 签名密钥至少需要 2048 位");
            }
        }
        RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(
                new RSAPublicKeySpec(secret.getModulus(), secret.getPublicExponent()));
        JWKSet keys = new JWKSet(new RSAKey.Builder(publicKey).privateKey(secret).keyIDFromThumbprint().build());
        return (selector, context) -> selector.select(keys);
    }

    @Bean
    public JwtDecoder jwtDecoder(JWKSource<SecurityContext> keys) {
        return OAuth2AuthorizationServerConfiguration.jwtDecoder(keys);
    }

    private OidcUserInfo userInfo(OAuth2Authorization grant) {
        OidcUserInfo.Builder info = OidcUserInfo.builder().subject(grant.getPrincipalName());
        PlatUser user = SecurityUtils.getLoginUser(grant);
        if (user != null && grant.getAccessToken().getToken().getScopes().contains("profile")) {
            info.preferredUsername(user.getName());
            if (user.getAvatar() != null) {
                info.picture(user.getAvatar());
            }
        }
        return info.build();
    }
}
