package cn.poria.gateway.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.cloud.context.config.annotation.RefreshScope;

import java.util.List;

/**
 * 绑定网关登录表单解密和验证码相关配置。
 *
 * @author lengleng
 * @date 2020/10/4
 */
@Data
@RefreshScope
@ConfigurationProperties("gateway")
public class GatewayConfigProperties {

    /** 登录表单的密码解密密钥，供 {@link cn.poria.gateway.filter.PasswordDecoderFilter} 使用。 */
    private String encodeKey;

    /** 配置为免验证码的客户端标识列表。 */
    private List<String> ignoreClients;
}
