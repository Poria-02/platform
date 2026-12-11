package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.common.data.datascope.DepartmentScope;
import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.dto.UserDTO;
import cn.poria.upms.api.entity.SysUser;
import cn.poria.upms.api.vo.response.user.UserVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

@Mapper
public interface SysUserMapper extends BaseMapper<SysUser> {
   record ScopeGrant(String permission, Integer dsType, String dsScope, Long userDeptId) { }

   List<ScopeGrant> listAdminScopeGrants(@Param("userId") String userId, @Param("roleIds") Set<String> roleIds,
                                        @Param("permissions") List<String> permissions);

   UserVO getUserVoByUsername(String username);

   SysUser getAdminUserByUsername(@Param("username") String username, @Param("scope") DepartmentScope scope);

   IPage<UserVO> getUserVosPage(Page page, @Param("query") UserDTO userDTO, @Param("scope") DepartmentScope scope);

   UserVO getUserVoById(@Param("id") Integer id, @Param("scope") DepartmentScope scope);

   SysUser lockUserForEdit(@Param("id") Long id, @Param("scope") DepartmentScope scope);

   List<DeptTree> listEditableDepartments(@Param("scope") DepartmentScope scope);

   Long lockDepartmentForCreate(@Param("deptId") Long deptId, @Param("dataScope") DataScope dataScope);

   List<SysUser> listUsersForDelete(@Param("ids") List<Long> ids, @Param("dataScope") DataScope dataScope,
                                    @Param("lockRows") boolean lockRows);
}
