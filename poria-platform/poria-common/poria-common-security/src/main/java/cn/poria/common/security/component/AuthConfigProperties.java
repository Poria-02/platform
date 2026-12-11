package cn.poria.common.security.component;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties("auth")
public class AuthConfigProperties {

    public String encodeKey;

    public boolean enable;
}
