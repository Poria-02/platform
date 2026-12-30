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

package cn.poria.gateway.handler;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.SecurityConstants;
import com.pig4cloud.captcha.ArithmeticCaptcha;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.util.FastByteArrayOutputStream;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.HandlerFunction;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;

/**
 * 生成算术验证码并以 PNG 图片响应。
 *
 * @author lengleng
 * @date 2018/7/5
 */
@Slf4j
@RequiredArgsConstructor
public class ImageCodeHandler implements HandlerFunction<ServerResponse> {

    private static final int DEFAULT_IMAGE_WIDTH = 100;

    private static final int DEFAULT_IMAGE_HEIGHT = 40;

    private final ReactiveStringRedisTemplate redisTemplate;

    @Override
    public Mono<ServerResponse> handle(ServerRequest serverRequest) {
        return Mono.defer(() -> {
            ArithmeticCaptcha captcha = new ArithmeticCaptcha(DEFAULT_IMAGE_WIDTH, DEFAULT_IMAGE_HEIGHT);
            String result = captcha.text();

            FastByteArrayOutputStream image = new FastByteArrayOutputStream();
            captcha.out(image);

            // 仅携带 randomStr 时保存验证码，写入完成后再返回图片。
            return Mono.justOrEmpty(serverRequest.queryParam("randomStr"))
                    .flatMap(randomStr -> redisTemplate.opsForValue().set(CacheConstants.DEFAULT_CODE_KEY + randomStr,
                            result, Duration.ofSeconds(SecurityConstants.CODE_TIME)))
                    .then(ServerResponse.ok().contentType(MediaType.IMAGE_PNG)
                            .body(BodyInserters.fromResource(new ByteArrayResource(image.toByteArray()))));
        }).subscribeOn(Schedulers.boundedElastic());
    }
}
