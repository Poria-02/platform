package cn.poria.upms.mapper;

import cn.poria.upms.api.entity.SysRole;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {
   record Administrator(Long roleId, Long userId, String lockFlag) { }

   List<Long> listAdminRoleIds(@Param("code") String code, @Param("lockRows") boolean lockRows);

   List<Administrator> listAdministrators(@Param("roleIds") List<Long> roleIds, @Param("lockRows") boolean lockRows);

   List<SysRole> listRolesByUserId(Long userId);

   Integer existSysRole(@Param("model") SysRole sysRole);
}
