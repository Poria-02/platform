package cn.poria.upms.api.vo.response.user;

import cn.poria.common.core.sensitive.Sensitive;
import cn.poria.common.core.sensitive.SensitiveTypeEnum;
import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysRole;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
@Schema(description = "前端用户展示对象")
public class UserVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "主键")
    private Long userId;

    @Schema(description = "用户名")
    private String username;

    @Schema(description = "密码")
    @JsonIgnore
    private String password;

    @Schema(description = "随机盐")
    @JsonIgnore
    private String salt;

    @Schema(description = "微信open id")
    private String wxOpenid;

    @Schema(description = "qq open id")
    private String qqOpenid;

    @Schema(description = "创建时间")
    private LocalDateTime createTime;

    @Schema(description = "修改时间")
    private LocalDateTime updateTime;

    @Schema(description = "删除标记,1:已删除,0:正常")
    private String delFlag;

    @Schema(description = "锁定标记,0:正常,9:已锁定")
    private String lockFlag;

    @Sensitive(type = SensitiveTypeEnum.MOBILE_PHONE)
    @Schema(description = "手机号")
    private String phone;

    @Schema(description = "头像")
    private String avatar;

    @Schema(description = "所属部门")
    private Long deptId;

    @Schema(description = "当前账号能否打开编辑表单并修改该用户")
    private boolean canEdit;

    @Schema(description = "当前账号能否删除该用户")
    private boolean canDelete;

    @Schema(description = "该用户是否为最后一个启用的系统管理员")
    private boolean lastAdministrator;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(description = "编辑详情中的可选目标部门")
    private List<DeptTree> editableDepartments;

    @Schema(description = "所属租户")
    private Integer tenantId;

    @Schema(description = "所属部门名称")
    private String deptName;

    @Schema(description = "管理端最后登陆时间")
    private String lastLoginTimeManager;

    @Schema(description = "运营端最后登陆时间")
    private String lastLoginTimeOperate;

    @Schema(description = "拥有的角色列表")
    private List<SysRole> roleList;
}
