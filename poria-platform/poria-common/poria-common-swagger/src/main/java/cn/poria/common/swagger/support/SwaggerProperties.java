package cn.poria.common.swagger.support;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 业务服务的接口文档配置。
 *
 * @date 2018/7/25 14:00
 */
@Data
@ConfigurationProperties("swagger")
public class SwaggerProperties {

    /** 文档标题。 */
    private String title = "接口文档";

    /** 接口版本。 */
    private String version = "1.0.0";
}
