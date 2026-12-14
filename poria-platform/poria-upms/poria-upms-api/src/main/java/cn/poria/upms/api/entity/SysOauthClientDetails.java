package cn.poria.upms.api.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.extension.activerecord.Model;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.io.Serial;

/**
 * OAuth 客户端注册记录。Auth 从内部接口读取认证凭据，管理页面仅返回可编辑配置。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "客户端信息")
public class SysOauthClientDetails extends Model<SysOauthClientDetails> {

    @Serial
    private static final long serialVersionUID = 1L;

    @TableId(value = "id", type = IdType.AUTO)
    @Schema(description = "id")
    private Integer id;

    @Schema(description = "客户端id")
    @NotBlank(message = "客户端id不能为空")
    private String clientId;

    /** 仅用于 UPMS 向认证中心传递本次读取的注册版本，不作为配置写入数据库。 */
    @TableField(exist = false)
    @Schema(hidden = true)
    @ToString.Exclude
    private String clientVersion;

    @Schema(description = "机密客户端新增时必填，更新留空保留原密钥，公开客户端无需密钥")
    @TableField(updateStrategy = FieldStrategy.NOT_NULL)
    @ToString.Exclude
    private String clientSecret;

    @Schema(description = "资源id列表")
    private String resourceIds;

    @Schema(description = "作用域")
    @NotBlank(message = "作用域不能为空")
    private String scope;

    @Schema(description = "授权方式")
    private String authorizedGrantTypes;

    @Schema(description = "回调地址")
    @TableField(updateStrategy = FieldStrategy.NOT_NULL)
    private String webServerRedirectUri;

    @Schema(description = "权限列表")
    private String authorities;

    @Schema(description = "请求令牌有效时间")
    private Integer accessTokenValidity;

    @Schema(description = "刷新令牌有效时间")
    private Integer refreshTokenValidity;

    @Schema(description = "扩展信息")
    @ToString.Exclude
    private String additionalInformation;

    @Schema(description = "是否自动放行")
    private String autoapprove;

    @TableLogic
    @Schema(description = "删除标记,1:已删除,0:正常")
    private String delFlag;

    @Schema(description = "支付密钥")
    @ToString.Exclude
    private String paySecret;
}
