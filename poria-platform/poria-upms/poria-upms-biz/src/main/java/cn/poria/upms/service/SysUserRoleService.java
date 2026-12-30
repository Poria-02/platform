package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysUserRole;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysUserRoleService extends IService<SysUserRole> {

    /** 清空用户的所有角色关联，保留用户和角色本身。 */
    Boolean deleteByUserId(Long userId);
}
