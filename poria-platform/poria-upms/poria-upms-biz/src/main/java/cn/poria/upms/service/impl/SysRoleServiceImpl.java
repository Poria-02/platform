package cn.poria.upms.service.impl;

import cn.poria.common.core.constant.enums.DataScopeTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.service.PlatAuthorizationVersionService;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.entity.SysRoleMenu;
import cn.poria.upms.mapper.SysRoleMapper;
import cn.poria.upms.mapper.SysRoleMenuMapper;
import cn.poria.upms.service.SysRoleMenuService;
import cn.poria.upms.service.SysRoleService;
import cn.poria.upms.support.AdminRoleGuard;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 维护角色和内置管理员保护。角色标识、实际数据范围或角色存续状态变化时使原授权失效。 */
@RequiredArgsConstructor
@Service
public class SysRoleServiceImpl extends ServiceImpl<SysRoleMapper, SysRole> implements SysRoleService {

    private final SysRoleMenuMapper sysRoleMenuMapper;

    private final SysRoleMenuService sysRoleMenuService;

    private final PlatAuthorizationVersionService versionService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean save(SysRole role) {
        checkRoleUnique(role);
        if (AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("系统管理员角色编码为保留编码");
        }
        role.setRoleId(null);
        if (!super.save(role)) {
            return false;
        }
        if (!Boolean.TRUE.equals(this.sysRoleMenuService.saveRoleMenus(Math.toIntExact(role.getRoleId()), ""))) {
            throw new ServiceException("角色默认个人中心权限保存失败");
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateById(SysRole role) {
        checkRoleUnique(role);
        SysRole current = getOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleId, role.getRoleId())
                .last("FOR UPDATE"));
        if (current == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        boolean codeChanged = !Objects.equals(current.getRoleCode(), role.getRoleCode());
        if (codeChanged && AdminRoleGuard.isReservedCode(current.getRoleCode())) {
            throw new ServiceException("不能修改系统管理员角色编码");
        }
        if (codeChanged && AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("系统管理员角色编码为保留编码");
        }
        role.setDelFlag(null);
        if (!super.updateById(role)) {
            return false;
        }
        SysRole saved = getById(current.getRoleId());
        if (!Objects.equals(current.getRoleCode(), saved.getRoleCode())
                || !Objects.equals(current.getDsType(), saved.getDsType())
                || !customScope(current).equals(customScope(saved))) {
            versionService.changeRolePermissions(List.of(current.getRoleId()));
        }
        return true;
    }

    private void checkRoleUnique(SysRole role) {
        if (this.baseMapper.existSysRole(role) > 0) {
            throw new ServiceException("已存在相同名称、相同标识的角色");
        }
    }

    /** 自定义部门按集合比较，调整排列顺序不改变数据权限。 */
    private Set<String> customScope(SysRole role) {
        if (DataScopeTypeEnum.fromType(role.getDsType()) != DataScopeTypeEnum.CUSTOM || role.getDsScope() == null) {
            return Set.of();
        }
        return Arrays.stream(role.getDsScope().split(","))
                .map(String::trim)
                .filter(id -> !id.isEmpty())
                .collect(Collectors.toSet());
    }

    @Override
    public List<SysRole> findRolesByUserId(Long userId) {
        return this.baseMapper.listRolesByUserId(userId);
    }

    @Override
    @Transactional(rollbackFor = {Exception.class})
    public Boolean removeRoleById(Integer id) {
        SysRole role = getOne(Wrappers.<SysRole>lambdaQuery()
                .eq(SysRole::getRoleId, id)
                .last("FOR UPDATE"));
        if (role == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        if (AdminRoleGuard.isReservedCode(role.getRoleCode())) {
            throw new ServiceException("不能删除系统管理员角色");
        }
        this.sysRoleMenuMapper.delete(Wrappers.<SysRoleMenu>lambdaUpdate().eq(SysRoleMenu::getRoleId, id));
        if (!this.removeById(id)) {
            throw new ServiceException("角色删除失败");
        }
        versionService.changeRolePermissions(List.of(role.getRoleId()));
        return true;
    }
}
