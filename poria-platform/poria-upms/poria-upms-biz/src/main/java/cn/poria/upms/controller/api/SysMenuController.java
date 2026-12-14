package cn.poria.upms.controller.api;

import cn.poria.common.core.constant.enums.MenuTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.log.annotation.SysLog;
import cn.poria.common.security.util.SecurityUtils;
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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 区分当前用户的导航菜单、菜单维护和按目标角色授权，避免将管理员专属入口暴露给其他用户。 */
@RequiredArgsConstructor
@RestController
@RequestMapping({"/menu"})
@Tag(name = "menu", description = "菜单管理模块")
@Slf4j
public class SysMenuController {

    private final SysMenuService sysMenuService;

    private final AdminRoleGuard adminRoleGuard;

    @GetMapping("/administrator")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree', 'sys_menu_add', 'sys_menu_edit', 'sys_menu_del')")
    @Operation(summary = "查询当前账号是否为系统管理员")
    public R<Boolean> isAdministrator() {
        return R.ok(this.adminRoleGuard.isAdministrator());
    }

    @GetMapping("/type-options")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree', 'sys_menu_add', 'sys_menu_edit')")
    @Operation(summary = "查询菜单类型")
    public R<List<Map<String, String>>> typeOptions() {
        return R.ok(Arrays.stream(MenuTypeEnum.values())
                .map(type -> Map.of("key", type.getDescription(), "value", type.getType(), "label", type.getLabel()))
                .toList());
    }

    @GetMapping
    @Operation(summary = "返回当前用户的树形菜单集合", description = "返回当前用户的树形菜单集合 (sys_menu_get)")
    public R getUserMenu(String type, Long parentId, String platform) {
        Set<MenuVO> all = new HashSet<>();
        AdminRoleGuard.Access access = adminRoleGuard.load(false);
        SecurityUtils.getRoles().stream()
                .filter(roleId -> access.administrator() || !access.roleIds().contains(roleId))
                .forEach(roleId -> all.addAll(this.sysMenuService.findMenuByRoleId(roleId, platform)));
        return R.ok(this.sysMenuService.filterMenu(all, type, parentId));
    }

    @GetMapping({"/tree"})
    @Operation(summary = "返回树形菜单集合", description = "返回树形菜单集合")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree')")
    public R getTree(boolean lazy, Long parentId, String type) {
        return R.ok(this.sysMenuService.treeMenu(lazy, parentId, type));
    }

    @GetMapping("/assignable/{roleId}")
    @PreAuthorize("@pms.hasPermission('sys_menu_tree') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "按目标角色返回可授权菜单")
    public R<List<MenuTree>> assignableMenus(@PathVariable Long roleId) {
        return R.ok(sysMenuService.assignableMenus(roleId));
    }

    @GetMapping({"/tree/{roleId}"})
    @Operation(summary = "返回角色的菜单集合", description = "返回角色的菜单集合")
    @PreAuthorize("@pms.hasPermission('sys_menu_role_tree')")
    public R getRoleTree(@PathVariable Long roleId) {
        Set<Long> restricted = adminRoleGuard.isAdministrator() ? Set.of() : sysMenuService.clientMenuIds();
        return R.ok(this.sysMenuService.findMenuByRoleId(roleId, null).stream()
                .map(MenuVO::getMenuId)
                .filter(id -> !restricted.contains(id))
                .collect(Collectors.toList()));
    }

    @GetMapping({"/{id}"})
    @Operation(summary = "通过ID查询菜单的详细信息", description = "通过ID查询菜单的详细信息 (sys_menu_detail)")
    @PreAuthorize("@pms.hasPermission('sys_menu_detail')")
    public R getById(@PathVariable Integer id) {
        if (!adminRoleGuard.isAdministrator() && sysMenuService.clientMenuIds().contains(id.longValue())) {
            throw new AccessDeniedException("只有系统管理员可以查看 OAuth 客户端菜单");
        }
        return R.ok(this.sysMenuService.getById(id));
    }

    @SysLog("新增菜单")
    @PostMapping
    @PreAuthorize("@pms.hasPermission('sys_menu_add') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "新增菜单", description = "新增菜单 (sys_menu_add)")
    public R save(@RequestBody @Valid SysMenu sysMenu) {
        if (!this.sysMenuService.save(sysMenu)) {
            throw new ServiceException("菜单新增失败");
        }
        return R.ok(sysMenu);
    }

    @SysLog("删除菜单")
    @DeleteMapping({"/{id}"})
    @PreAuthorize("@pms.hasPermission('sys_menu_del') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "删除菜单", description = "删除菜单 (sys_menu_del)")
    public R removeById(@PathVariable Long id) {
        return this.sysMenuService.removeMenuById(id);
    }

    @SysLog("更新菜单")
    @PutMapping
    @PreAuthorize("@pms.hasPermission('sys_menu_edit') && @adminRoleGuard.isAdministrator()")
    @Operation(summary = "更新菜单", description = "更新菜单 (sys_menu_edit)")
    public R update(@RequestBody @Valid SysMenu sysMenu) {
        return R.ok(this.sysMenuService.updateMenuById(sysMenu));
    }
}
