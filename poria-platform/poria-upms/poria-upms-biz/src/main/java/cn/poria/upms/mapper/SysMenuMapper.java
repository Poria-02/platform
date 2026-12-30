package cn.poria.upms.mapper;

import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import java.util.List;
import java.util.Set;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysMenuMapper extends BaseMapper<SysMenu> {
   List<MenuVO> listMenusByRoleIds(@Param("roleIds") List<Long> roleIds, @Param("platform") String platform,
                                   @Param("adminRoleIds") List<Long> adminRoleIds, @Param("restrictedIds") Set<Long> restrictedIds);

   List<String> listPermissionsByRoleIds(String roleIds);
}
