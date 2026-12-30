package cn.poria.upms.service;

import cn.poria.common.core.util.R;
import cn.poria.upms.api.dto.MenuTree;
import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;
import java.util.Set;

/** 提供动态导航、角色授权树和菜单层级维护，登录与管理端共用角色菜单过滤规则。 */
public interface SysMenuService extends IService<SysMenu> {

   List<MenuVO> findMenuByRoleId(Long roleId, String platform);

   List<MenuVO> findMenusByRoleIds(List<Long> roleIds, String platform);

   List<MenuTree> getUserMenu(String type, Long parentId, String platform);

   R removeMenuById(Long id);

   Boolean updateMenuById(SysMenu sysMenu);

   List<MenuTree> treeMenu(boolean lazy, Long parentId, String type);

   /** 根据被授权角色生成可选菜单，普通角色不包含 OAuth 客户端管理功能。 */
   List<MenuTree> assignableMenus(Long roleId);

   /** 返回管理员专属的客户端菜单及按钮 ID。 */
   Set<Long> clientMenuIds();

   List<MenuTree> filterMenu(Set<MenuVO> voSet, String type, Long parentId);
}
