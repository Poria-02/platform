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

package cn.poria.auth.handler;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationListener;
import org.springframework.security.authentication.event.LogoutSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * 监听预认证用户退出事件，记录退出账号。
 *
 * @author zhangran
 * @date 2022-06-02
 */
@Slf4j
@Component
public class PlatLogoutSuccessEventHandler implements ApplicationListener<LogoutSuccessEvent> {

    @Override
    public void onApplicationEvent(LogoutSuccessEvent event) {
        if (event.getSource() instanceof PreAuthenticatedAuthenticationToken authentication) {
            handle(authentication);
        }
    }

    /** 退出日志只记录用户名，避免打印完整的登录对象。 */
    public void handle(Authentication authentication) {
        log.info("用户：{} 退出成功", authentication.getName());
//		SysLog logVo = SysLogUtils.getSysLog();
//		logVo.setTitle("退出成功");
//		// 发送异步日志事件
//		Long startTime = System.currentTimeMillis();
//		Long endTime = System.currentTimeMillis();
//		logVo.setTime(endTime - startTime);

        // 设置对应的token
//		WebUtils.getRequest().ifPresent(request -> logVo.setParams(request.getHeader(HttpHeaders.AUTHORIZATION)));

        // 这边设置ServiceId
//		if (authentication instanceof PreAuthenticatedAuthenticationToken) {
//			logVo.setServiceId(authentication.getCredentials().toString());
//		}
//		logVo.setCreateBy(authentication.getName());
//		logVo.setUpdateBy(authentication.getName());
//		SpringContextHolder.publishEvent(new SysLogEvent(logVo));
    }
}
