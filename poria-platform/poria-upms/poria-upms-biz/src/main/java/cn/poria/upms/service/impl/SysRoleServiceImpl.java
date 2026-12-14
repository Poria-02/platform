package cn.poria.upms.service.impl;

import cn.poria.common.core.exception.ServiceException;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.entity.SysRoleMenu;
import cn.poria.upms.mapper.SysRoleMapper;
import cn.poria.upms.mapper.SysRoleMenuMapper;
import cn.poria.upms.service.SysRoleService;
import cn.poria.upms.service.SysRoleMenuService;
import cn.poria.upms.support.AdminRoleGuard;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@RequiredArgsConstructor
@Service
public class SysRoleServiceImpl extends ServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    private final SysRoleMenuMapper sysRoleMenuMapper;

    private final SysRoleMenuService sysRoleMenuService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean save(SysRole role) {
        if (AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("系统管理员角色编码为保留编码");
        }
        role.setRoleId(null);
        if (!super.save(role)) {
            return false;
        }
        if (!Boolean.TRUE.equals(this.sysRoleMenuService.saveRoleMenus(
                role.getRoleCode(), Math.toIntExact(role.getRoleId()), ""))) {
            throw new ServiceException("角色默认个人中心权限保存失败");
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateById(SysRole role) {
        SysRole current = this.getById(role.getRoleId());
        if (current == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        if (AdminRoleGuard.isReservedCode(current.getRoleCode())) {
            if (!current.getRoleCode().equals(role.getRoleCode())) {
                throw new ServiceException("不能修改系统管理员角色编码");
            }
        } else if (AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("系统管理员角色编码为保留编码");
        }
        role.setDelFlag(null);
        return super.updateById(role);
    }

    public List<SysRole> findRolesByUserId(Long userId) {
        return this.baseMapper.listRolesByUserId(userId);
    }

    @Transactional(rollbackFor = {Exception.class})
    public Boolean removeRoleById(Integer id) {
        SysRole role = this.getById(id);
        if (role == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        if (AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("不能删除系统管理员角色");
        }
        this.sysRoleMenuMapper.delete(Wrappers.<SysRoleMenu>lambdaUpdate().eq(SysRoleMenu::getRoleId, id));
        return this.removeById(id);
    }

    public Boolean existSysRole(SysRole sysRole) {
        return this.getBaseMapper().existSysRole(sysRole) > 0;
    }
}
