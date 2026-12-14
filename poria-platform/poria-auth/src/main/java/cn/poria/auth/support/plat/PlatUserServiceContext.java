package cn.poria.auth.support.plat;

import cn.poria.common.security.service.PlatLoginModel;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.service.PlatUserLoginService;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 根据客户端允许的 loginType 分派认证。新增渠道只需实现渠道接口并显式加入允许的配置。
 */
@Component
@RequiredArgsConstructor
public class PlatUserServiceContext {

    private final Map<String, PlatUserLoginService> channels;

    public PlatUser authenticate(PlatLoginModel model, OAuthClientPolicy policy) {
        String type = model.getLoginType();
        PlatUserLoginService channel = channels.get(PlatUserLoginService.SERVICE_ID + type);
        if (channel == null || type == null || !policy.allowedLoginTypes().contains(type)) {
            throw new BadCredentialsException("当前客户端未启用该登录方式");
        }
        PlatUser user = channel.authenticate(model);
        if (!type.equals(user.getLoginType()) || !user.isEnabled() || !user.isAccountNonLocked()
                || !user.isAccountNonExpired() || !user.isCredentialsNonExpired()) {
            throw new BadCredentialsException("账号不可用");
        }
        user.eraseCredentials();
        return user;
    }
}
