package cn.poria.upms.api.dto;

import cn.poria.upms.api.entity.SysUser;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serializable;
import java.util.Map;

/** UPMS 交给认证中心的登录快照。版本字段只用于校验会话，不进入浏览器用户摘要。 */
@Data
@Schema(description = "用户信息")
public class UserInfo implements Serializable {

    @Schema(description = "用户基本信息")
    private SysUser sysUser;

    @Schema(description = "权限标识集合")
    private String[] permissions;

    @Schema(description = "角色标识集合")
    private Long[] roles;

    @Schema(hidden = true)
    private String userVersion;

    @Schema(hidden = true)
    private String freezeVersion;

    @Schema(hidden = true)
    private String passwordVersion;

    @Schema(hidden = true)
    private int passwordValidDays;

    @Schema(hidden = true)
    private String passwordPolicyVersion;

    @Schema(hidden = true)
    private Map<String, String> permissionVersions;
}
