package cn.poria.upms.api.vo.response.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/** 当前登录用户仍持有的角色及其数据范围。 */
@Data
public class RoleScopeVo {

    @Schema(description = "角色ID")
    private Long roleId;

    @Schema(description = "数据权限类型")
    private Integer dsType;

    @Schema(description = "自定义范围的部门ID，多个用逗号分隔")
    private String dsScope;

    @Schema(description = "用户当前所属部门ID")
    private Long userDeptId;

    @Schema(description = "角色删除标记，0 正常，1 已删除")
    private String delFlag;
}
