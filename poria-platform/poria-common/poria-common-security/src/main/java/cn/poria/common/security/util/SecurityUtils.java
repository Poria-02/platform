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

package cn.poria.common.security.util;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.security.service.PlatUser;
import lombok.experimental.UtilityClass;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;

import java.security.Principal;
import java.util.ArrayList;
import java.util.List;

/**
 * 安全工具类
 *
 * @author L.cm
 */
@UtilityClass
public class SecurityUtils {

    public Authentication getAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    /** 匿名请求、未完成认证的请求和服务凭证都没有平台用户。 */
    public PlatUser getUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        return authentication.getPrincipal() instanceof PlatUser user ? user : null;
    }

    public PlatUser getUser() {
        return getUser(getAuthentication());
    }

    /** 只从授权码对应的登录身份取用户，不回退到发起本次请求的操作人。 */
    public PlatUser getLoginUser(OAuth2Authorization authorization) {
        if (authorization == null
                || !AuthorizationGrantType.AUTHORIZATION_CODE.equals(authorization.getAuthorizationGrantType())) {
            return null;
        }
        Object principal = authorization.getAttribute(Principal.class.getName());
        return principal instanceof Authentication identity ? getUser(identity) : null;
    }

    /** 需要用户 ID 的操作必须有登录身份。 */
    public String getSId() {
        PlatUser user = getUser();
        if (user == null) {
            throw new AccessDeniedException("请先使用平台账号登录");
        }
        return user.getId();
    }

    /** 仅提取平台的数字角色 ID，忽略 Spring 的匿名角色和其他命名角色。 */
    public List<Long> getRoles() {
        Authentication authentication = getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return List.of();
        }

        List<Long> roleIds = new ArrayList<>();
        for (GrantedAuthority granted : authentication.getAuthorities()) {
            String authority = granted.getAuthority();
            if (authority == null || !authority.startsWith(SecurityConstants.ROLE)) {
                continue;
            }
            try {
                roleIds.add(Long.parseLong(authority.substring(SecurityConstants.ROLE.length())));
            } catch (NumberFormatException ignored) {
                // 例如 ROLE_ANONYMOUS，没有对应的平台角色 ID。
            }
        }
        return roleIds;
    }
}
