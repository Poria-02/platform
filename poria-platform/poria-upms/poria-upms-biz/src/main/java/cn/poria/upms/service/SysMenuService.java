package cn.poria.upms.service;

import cn.poria.upms.api.dto.MenuTree;
import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Set;

/** 提供动态导航、角色授权树和菜单层级维护，登录与管理端共用角色菜单过滤规则。 */
public interface SysMenuService extends IService<SysMenu> {

    List<MenuVO> findMenuByRoleId(Long roleId, String platform);

    /** 合并指定角色在目标平台的菜单，受限菜单只接受来自管理员角色的授权。 */
    List<MenuVO> findMenusByRoleIds(List<Long> roleIds, String platform);

    /** 按当前登录角色生成导航树，展示管理员专属菜单前再次核对管理员身份。 */
    List<MenuTree> getUserMenu(String type, Long parentId, String platform);

    /** 删除无下级的菜单及角色关联，更新受影响角色的权限版本。 */
    boolean removeMenuById(Long id);

    Boolean updateMenuById(SysMenu sysMenu);

    /** 按当前操作人的权限生成菜单管理树，懒加载时只查指定节点的直接下级。 */
    List<MenuTree> treeMenu(boolean lazy, Long parentId, String type);

    /** 根据被授权角色生成可选菜单，普通角色不包含 OAuth 客户端管理功能。 */
    List<MenuTree> assignableMenus(Long roleId);

    /** 返回管理员专属的客户端菜单及按钮 ID。 */
    Set<Long> clientMenuIds();

    /** 顶栏模式只保留顶部菜单，其他导航模式排除按钮。 */
    List<MenuTree> filterMenu(Set<MenuVO> voSet, String type, Long parentId);
}
