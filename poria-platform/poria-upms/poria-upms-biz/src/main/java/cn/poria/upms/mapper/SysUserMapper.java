package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.vo.response.role.RoleScopeVo;
import cn.poria.upms.api.vo.response.user.UserVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.MapKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {

    /** 仅查询未冻结账号仍持有的指定角色，返回数据范围配置和用户当前部门。 */
    List<RoleScopeVo> listUserScopeRoles(@Param("userId") String userId, @Param("roleIds") Set<String> roleIds);

    /** 在指定角色和权限标识中复核当前管理端授权，权限标识区分大小写。 */
    Set<String> listAdminPermissions(@Param("userId") String userId, @Param("roleIds") Set<String> roleIds,
            @Param("permissions") List<String> permissions);

    UserVO getUserVoByUsername(String username);

    /** 按用户名查询可见账号的管理信息，结果不含密码和盐值。 */
    SysUser getAdminUserByUsername(@Param("username") String username, @Param("dataScope") DataScope dataScope);

    /** 先按用户分页，用户名模糊匹配，手机号去除首尾空格后精确匹配。 */
    IPage<UserVO> getUserVosPage(Page<?> page, @Param("query") UserDTO userDto,
            @Param("dataScope") DataScope dataScope);

    /** 批量查询当前页用户的有效角色，以用户 ID 为键，无有效角色的用户不在结果中。 */
    @MapKey("userId")
    Map<Long, UserVO> listRolesByUserIds(@Param("userIds") List<Long> userIds);

    UserVO getUserVoById(@Param("id") Integer id, @Param("dataScope") DataScope dataScope);

    /** 在数据范围内锁定目标账号，读取编辑前的资料和冻结状态。 */
    SysUser lockUserForEdit(@Param("id") Long id, @Param("dataScope") DataScope dataScope);

    /** 只查询直属于指定部门的可见用户，不展开下级。 */
    List<SysUser> listUsersByDept(@Param("deptId") Long deptId, @Param("dataScope") DataScope dataScope);

    /** 锁定新账号的目标部门，防止创建账号期间部门被删除。 */
    Long lockDepartmentForCreate(@Param("deptId") Long deptId, @Param("dataScope") DataScope dataScope);

    /** 锁定待删除账号，返回权限复核与会话、缓存清理所需的字段。 */
    SysUser lockUserForDelete(@Param("id") Long id, @Param("dataScope") DataScope dataScope);
}
