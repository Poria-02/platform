package cn.poria.upms.config;

import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.upms.service.SysPublicParamService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * 校对直接在数据库调整的管理台密码有效期。参数管理接口依旧随事务立即发布；
 * 这里仅补充外部修改，避免业务接口逐次查库。
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableScheduling
@RequiredArgsConstructor
public class PasswordPolicySync {

    private final SysPublicParamService params;
    private final PlatRedisOAuth2AuthorizationService authorizationService;

    @Scheduled(initialDelayString = "${auth.password-policy-sync-ms:5000}",
            fixedDelayString = "${auth.password-policy-sync-ms:5000}")
    public void sync() {
        try {
            authorizationService.getAdminPasswordPolicy(params::getPasswordValidDays);
        } catch (RuntimeException ex) {
            log.warn("密码有效期同步暂时不可用，下次继续校对，异常类型 {}", ex.getClass().getSimpleName());
        }
    }
}
