package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysRoleMenu;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysRoleMenuService extends IService<SysRoleMenu> {

    /**
     * 保存目标角色的菜单授权，自动保留个人中心、消息查看入口及相关目录。
     *
     * @param roleId 被授权的角色 ID
     * @param menuIds 逗号分隔的菜单 ID，留空时只保留默认授权
     * @return 保存完成或授权集合未变化时返回 {@code true}
     */
    Boolean saveRoleMenus(Integer roleId, String menuIds);
}
