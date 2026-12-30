package cn.poria.upms.mapper;

import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;
import java.util.Set;

@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {

    /** 合并指定角色的菜单，受限菜单仅保留来自管理员角色的授权。 */
    List<MenuVO> listMenusByRoleIds(
            @Param("roleIds") List<Long> roleIds,
            @Param("platform") String platform,
            @Param("adminRoleIds") List<Long> adminRoleIds,
            @Param("restrictedIds") Set<Long> restrictedIds);

    /** {@code roleIds} 绑定为单个参数，不会拆分逗号分隔的角色 ID。 */
    List<String> listPermissionsByRoleIds(String roleIds);
}
