package cn.poria.upms.api.vo.response.client;

import cn.poria.common.core.exception.ServiceException;
import cn.poria.upms.api.dto.OAuthClientPolicy;
import cn.poria.upms.api.entity.SysOauthClientDetails;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;

/**
 * 管理台的客户端配置视图。只返回允许管理员编辑的字段，避免向浏览器发送
 * 客户端密钥、支付密钥或扩展配置中其他系统使用的私有参数。
 */
@Getter
@Schema(description = "OAuth 客户端管理信息")
public class OAuthClientVO {

    @Schema(description = "记录主键")
    private final Integer id;

    @Schema(description = "客户端 ID")
    private final String clientId;

    @Schema(description = "授权范围")
    private final String scope;

    @Schema(description = "授权方式")
    private final String authorizedGrantTypes;

    @Schema(description = "回调地址")
    private final String webServerRedirectUri;

    @Schema(description = "访问令牌有效期（秒）")
    private final Integer accessTokenValidity;

    @Schema(description = "刷新令牌有效期（秒）")
    private final Integer refreshTokenValidity;

    @Schema(description = "是否自动授权")
    private final String autoapprove;

    @Schema(description = "登录渠道与会话策略")
    private OAuthClientPolicy policy;

    @Schema(description = "历史配置不兼容时给管理员的修复提示")
    private String configurationError;

    public OAuthClientVO(SysOauthClientDetails client) {
        this.id = client.getId();
        this.clientId = client.getClientId();
        this.scope = client.getScope();
        this.authorizedGrantTypes = client.getAuthorizedGrantTypes();
        this.webServerRedirectUri = client.getWebServerRedirectUri();
        this.accessTokenValidity = client.getAccessTokenValidity();
        this.refreshTokenValidity = client.getRefreshTokenValidity();
        this.autoapprove = client.getAutoapprove();
        try {
            this.policy = OAuthClientPolicy.parse(client.getAdditionalInformation());
            OAuthClientPolicy.validate(client);
            if (!policy.isPublicClient()) {
                if (client.getClientSecret() == null || client.getClientSecret().isBlank()) {
                    this.configurationError = "机密客户端缺少密钥，请配置新密钥";
                } else if (!client.getClientSecret().startsWith("{bcrypt}")) {
                    this.configurationError = "旧密钥尚未升级，留空保存即可升级为 BCrypt 摘要，也可以设置新密钥";
                }
            }
        } catch (ServiceException e) {
            this.configurationError = e.getMessage();
        }
    }
}
