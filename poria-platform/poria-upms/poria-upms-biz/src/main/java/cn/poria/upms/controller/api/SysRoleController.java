package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.enums.DataScopeTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.common.data.datascope.DataScopeRoleProvider;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.vo.request.role.RoleMenuModel;
import cn.poria.upms.service.SysRoleMenuService;
import cn.poria.upms.service.SysRoleService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@RequiredArgsConstructor
@RestController
@RequestMapping({"/role"})
@Tag(name = "role", description = "角色管理模块")
public class SysRoleController {

    private final SysRoleService sysRoleService;

    private final SysRoleMenuService sysRoleMenuService;

    private final DataScopeRoleProvider dataScopeRoleProvider;

    @GetMapping("/data-scope-options")
    @PreAuthorize("@pms.hasPermission('sys_role_list', 'sys_role_add', 'sys_role_edit')")
    @Operation(summary = "查询角色数据权限类型")
    public R<List<Map<String, Object>>> dataScopeOptions() {
        return R.ok(Arrays.stream(DataScopeTypeEnum.values())
                .map(scope -> Map.<String, Object>of("key", scope.name(), "value", scope.getType(),
                        "label", scope.getLabel(), "description", scope.getDescription()))
                .toList());
    }

    @GetMapping("/data-scope")
    @Operation(summary = "查询当前用户的角色数据范围", description = "根据当前登录用户的角色查询，不接受客户端指定角色 ID")
    public R<List<cn.poria.common.data.datascope.SysRole>> dataScope() {
        PlatUser user = SecurityUtils.getUser();
        if (user == null) {
            throw new ServiceException("请先登录");
        }
        return R.ok(dataScopeRoleProvider.getRoles(user.getRoles()));
    }

    @GetMapping({"/{id}"})
    @PreAuthorize("@pms.hasPermission('sys_role_get')")
    @Operation(summary = "通过ID查询角色信息", description = "通过ID查询角色信息 (sys_role_get)")
    public R getById(@PathVariable Integer id) {
        return R.ok(this.sysRoleService.getById(id));
    }

    @SysLog("添加角色")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_role_add') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "添加角色", description = "添加角色 (sys_role_add)")
    public R save(@RequestBody @Valid SysRole sysRole) {
        if (this.sysRoleService.existSysRole(sysRole)) {
            throw new ServiceException("已存在相同名称、相同标识的角色");
        } else {
            return R.ok(this.sysRoleService.save(sysRole));
        }
    }

    @SysLog("修改角色")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_role_edit') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "修改角色", description = "修改角色 (sys_role_edit)")
    public R update(@RequestBody @Valid SysRole sysRole) {
        if (this.sysRoleService.existSysRole(sysRole)) {
            throw new ServiceException("已存在相同名称、相同标识的角色");
        } else {
            return R.ok(this.sysRoleService.updateById(sysRole));
        }
    }

    @SysLog("删除角色")
    @DeleteMapping({"/{id}"})
    @PreAuthorize("@pms.hasPermission('sys_role_del') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "删除角色", description = "删除角色 (sys_role_del)")
    public R removeById(@PathVariable Integer id) {
        return R.ok(this.sysRoleService.removeRoleById(id));
    }

    @GetMapping({"/list"})
    @PreAuthorize("@pms.hasPermission('sys_role_list')")
    @Operation(summary = "获取角色列表", description = "获取角色列表 (sys_role_list)")
    public R listRoles() {
        return R.ok(this.sysRoleService.list(Wrappers.emptyWrapper()));
    }

    @GetMapping({"/page"})
    @PreAuthorize("@pms.hasPermission('sys_role_page')")
    @Operation(summary = "分页查询角色信息", description = "分页查询角色信息 (sys_role_page)")
    public R getRolePage(Page page) {
        return R.ok(this.sysRoleService.page(page, Wrappers.emptyWrapper()));
    }

    @SysLog("更新角色菜单")
    @PutMapping({"/menu"})
    @PreAuthorize("@pms.hasPermission('sys_role_perm') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "更新角色菜单", description = "更新角色菜单 (sys_role_perm)")
    public R saveRoleMenus(@RequestBody RoleMenuModel roleMenuModel) {
        SysRole sysRole = this.sysRoleService.getById(roleMenuModel.getRoleId());
        if (sysRole == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        return R.ok(this.sysRoleMenuService.saveRoleMenus(
                sysRole.getRoleCode(), roleMenuModel.getRoleId(), roleMenuModel.getMenuIds()));
    }
}
