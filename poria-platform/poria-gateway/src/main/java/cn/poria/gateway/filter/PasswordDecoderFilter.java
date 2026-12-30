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

package cn.poria.gateway.filter;

import cn.hutool.core.util.CharsetUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.Mode;
import cn.hutool.crypto.Padding;
import cn.hutool.crypto.symmetric.AES;
import cn.hutool.http.HttpUtil;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.gateway.config.GatewayConfigProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.http.MediaType;
import org.springframework.http.codec.HttpMessageReader;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.web.reactive.function.server.HandlerStrategies;
import org.springframework.web.reactive.function.server.ServerRequest;
import reactor.core.publisher.Mono;

import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import java.nio.charset.Charset;
import java.util.List;
import java.util.Map;

/**
 * 转发令牌请求前解密登录表单中的密码，刷新令牌时跳过。
 *
 * @author lengleng
 * @date 2019 /2/1
 */
@Slf4j
@RequiredArgsConstructor
public class PasswordDecoderFilter extends AbstractGatewayFilterFactory<Object> {

    private static final List<HttpMessageReader<?>> MESSAGE_READERS = HandlerStrategies.withDefaults().messageReaders();

    private static final String PASSWORD = "password";

    private static final String KEY_ALGORITHM = "AES";

    private final GatewayConfigProperties gatewayConfig;

    @Override
    public GatewayFilter apply(Object config) {
        return (exchange, chain) -> {
            ServerHttpRequest request = exchange.getRequest();
            if (!StrUtil.containsAnyIgnoreCase(request.getURI().getPath(), SecurityConstants.OAUTH_TOKEN_URL)
                    || StrUtil.equals(SecurityConstants.REFRESH_TOKEN,
                            request.getQueryParams().getFirst("grant_type"))) {
                return chain.filter(exchange);
            }

            Mono<String> body = ServerRequest.create(exchange, MESSAGE_READERS)
                    .bodyToMono(String.class)
                    .filter(StrUtil::isNotEmpty)
                    .map(this::decryptPassword);
            return RewrittenBodyRequest.forward(exchange, chain, body, MediaType.APPLICATION_FORM_URLENCODED);
        };
    }

    private String decryptPassword(String body) {
        Map<String, String> params = HttpUtil.decodeParamMap(body, CharsetUtil.CHARSET_UTF_8);
        if (params.containsKey(PASSWORD)) {
            byte[] key = gatewayConfig.getEncodeKey().getBytes();
            AES aes = new AES(Mode.CFB, Padding.NoPadding,
                    new SecretKeySpec(key, KEY_ALGORITHM), new IvParameterSpec(key));
            params.put(PASSWORD, aes.decryptStr(params.get(PASSWORD)));
        } else {
            log.error("非法请求数据:{}", body);
        }
        return HttpUtil.toParams(params, Charset.defaultCharset(), true);
    }
}
