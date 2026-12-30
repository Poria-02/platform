package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.common.data.datascope.DepartmentScope;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.entity.SysUser;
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
   List<DepartmentScope.Role> listUserScopeRoles(@Param("userId") String userId);

   Set<String> listAdminPermissions(@Param("userId") String userId, @Param("roleIds") Set<String> roleIds,
                                    @Param("permissions") List<String> permissions);

   UserVO getUserVoByUsername(String username);

   SysUser getAdminUserByUsername(@Param("username") String username, @Param("dataScope") DataScope dataScope);

   IPage<UserVO> getUserVosPage(Page<?> page, @Param("query") UserDTO userDTO, @Param("dataScope") DataScope dataScope);

   @MapKey("userId")
   Map<Long, UserVO> listRolesByUserIds(@Param("userIds") List<Long> userIds);

   UserVO getUserVoById(@Param("id") Integer id, @Param("dataScope") DataScope dataScope);

   SysUser lockUserForEdit(@Param("id") Long id, @Param("dataScope") DataScope dataScope);

   List<SysUser> listUsersByDept(@Param("deptId") Long deptId, @Param("dataScope") DataScope dataScope);

   Long lockDepartmentForCreate(@Param("deptId") Long deptId, @Param("dataScope") DataScope dataScope);

   SysUser lockUserForDelete(@Param("id") Long id, @Param("dataScope") DataScope dataScope);
}
