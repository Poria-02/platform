package cn.poria.upms.mapper;

import cn.poria.upms.api.entity.SysRole;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysRoleMapper extends BaseMapper<SysRole> {

    record Administrator(Long roleId, Long userId, String lockFlag) {
    }

    /** 严格匹配角色编码，写操作可按角色 ID 升序锁定有效角色。 */
    List<Long> listAdminRoleIds(@Param("code") String code, @Param("lockRows") boolean lockRows);

    /** 按角色和用户 ID 顺序读取管理员关联，返回冻结标记，由调用方判断可用管理员人数。 */
    List<Administrator> listAdministrators(@Param("roleIds") List<Long> roleIds, @Param("lockRows") boolean lockRows);

    List<SysRole> listRolesByUserId(Long userId);

    /** 统计名称和编码同时相同的角色数，编辑时排除当前角色。 */
    Integer existSysRole(@Param("model") SysRole sysRole);
}
