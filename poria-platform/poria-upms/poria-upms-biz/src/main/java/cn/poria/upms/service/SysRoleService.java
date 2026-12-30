package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysRole;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

public interface SysRoleService extends IService<SysRole> {

    List<SysRole> findRolesByUserId(Long userId);

    /** 删除角色并清理菜单授权，系统管理员角色禁止删除。 */
    Boolean removeRoleById(Integer id);
}
