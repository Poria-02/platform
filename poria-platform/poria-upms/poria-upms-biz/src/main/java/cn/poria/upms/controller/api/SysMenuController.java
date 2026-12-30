package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.enums.MenuTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.upms.api.dto.MenuTree;
import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import cn.poria.upms.service.SysMenuService;
import cn.poria.upms.support.AdminRoleGuard;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 区分当前用户的导航菜单、菜单维护和按目标角色授权，避免将管理员专属入口暴露给其他用户。 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/menu")
@Tag(name = "menu", description = "菜单管理模块")
@Slf4j
public class SysMenuController {

    private final SysMenuService sysMenuService;

    private final AdminRoleGuard adminRoleGuard;

    @GetMapping("/administrator")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree', 'sys_menu_add', 'sys_menu_edit', 'sys_menu_del')")
    @Operation(summary = "查询当前账号是否为系统管理员", description = "任一权限：sys_menu_tree、sys_menu_add、sys_menu_edit、sys_menu_del")
    public R<Boolean> isAdministrator() {
        return R.ok(this.adminRoleGuard.isAdministrator());
    }

    @GetMapping("/type-options")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree', 'sys_menu_add', 'sys_menu_edit')")
    @Operation(summary = "查询菜单类型", description = "任一权限：sys_menu_tree、sys_menu_add、sys_menu_edit")
    public R<List<Map<String, String>>> typeOptions() {
        return R.ok(Arrays.stream(MenuTypeEnum.values())
                .map(type -> Map.of("key", type.getDescription(), "value", type.getType(), "label", type.getLabel()))
                .toList());
    }

    @GetMapping
    @Operation(summary = "查询当前用户的导航菜单")
    public R<List<MenuTree>> getUserMenu(String type, Long parentId, String platform) {
        return R.ok(this.sysMenuService.getUserMenu(type, parentId, platform));
    }

    @GetMapping("/tree")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree')")
    @Operation(summary = "查询菜单树", description = "权限：sys_menu_tree")
    public R<List<MenuTree>> getTree(boolean lazy, Long parentId, String type) {
        return R.ok(this.sysMenuService.treeMenu(lazy, parentId, type));
    }

    @GetMapping("/assignable/{roleId}")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "查询角色可授权的菜单", description = "仅限系统管理员 (权限：sys_menu_tree)")
    public R<List<MenuTree>> assignableMenus(@PathVariable Long roleId) {
        return R.ok(sysMenuService.assignableMenus(roleId));
    }

    @GetMapping("/tree/{roleId}")
    @PreAuthorize("@pms.hasPermission('sys_menu_role_tree')")
    @Operation(summary = "查询角色已授权的菜单 ID", description = "非管理员不返回 OAuth 客户端菜单 ID (权限：sys_menu_role_tree)")
    public R<List<Long>> getRoleMenuIds(@PathVariable Long roleId) {
        Set<Long> restricted = adminRoleGuard.isAdministrator() ? Set.of() : sysMenuService.clientMenuIds();
        return R.ok(this.sysMenuService.findMenuByRoleId(roleId, null).stream()
                .map(MenuVO::getMenuId)
                .filter(id -> !restricted.contains(id))
                .collect(Collectors.toList()));
    }

    @GetMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_menu_detail')")
    @Operation(summary = "按 ID 查询菜单", description = "权限：sys_menu_detail")
    public R<SysMenu> getById(@PathVariable Integer id) {
        if (!adminRoleGuard.isAdministrator() && sysMenuService.clientMenuIds().contains(id.longValue())) {
            throw new AccessDeniedException("只有系统管理员可以查看 OAuth 客户端菜单");
        }
        return R.ok(this.sysMenuService.getById(id));
    }

    @SysLog("新增菜单")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_menu_add') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "新增菜单", description = "仅限系统管理员 (权限：sys_menu_add)")
    public R<SysMenu> save(@RequestBody @Valid SysMenu sysMenu) {
        if (!this.sysMenuService.save(sysMenu)) {
            throw new ServiceException("菜单新增失败");
        }
        return R.ok(sysMenu);
    }

    @SysLog("删除菜单")
    @DeleteMapping("/{id}")
    @PreAuthorize("@pms.hasPermission('sys_menu_del') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "删除菜单", description = "仅限系统管理员 (权限：sys_menu_del)")
    public R<Boolean> removeById(@PathVariable Long id) {
        return R.ok(this.sysMenuService.removeMenuById(id));
    }

    @SysLog("更新菜单")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_menu_edit') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "修改菜单", description = "仅限系统管理员 (权限：sys_menu_edit)")
    public R<Boolean> update(@RequestBody @Valid SysMenu sysMenu) {
        return R.ok(this.sysMenuService.updateMenuById(sysMenu));
    }
}
