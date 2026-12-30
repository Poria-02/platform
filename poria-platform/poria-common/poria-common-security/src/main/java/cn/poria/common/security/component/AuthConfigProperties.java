package cn.poria.common.security.component;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** 管理端登录和改密共用的密码解密开关与密钥。 */
@Data
@ConfigurationProperties("auth")
public class AuthConfigProperties {

    public String encodeKey;

    public boolean enable;
}
