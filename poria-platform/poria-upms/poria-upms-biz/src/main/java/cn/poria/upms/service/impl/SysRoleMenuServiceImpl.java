package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.enums.MenuTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.service.PlatAuthorizationVersionService;
import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.entity.SysRoleMenu;
import cn.poria.upms.mapper.SysMenuMapper;
import cn.poria.upms.mapper.SysRoleMapper;
import cn.poria.upms.mapper.SysRoleMenuMapper;
import cn.poria.upms.service.SysRoleMenuService;
import cn.poria.upms.support.AdminRoleGuard;
import cn.poria.upms.support.ClientMenuPolicy;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.CacheManager;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 保存角色菜单授权，补齐平台默认入口并校验目标角色是否允许持有 OAuth 客户端权限。 */
@RequiredArgsConstructor
@Service
public class SysRoleMenuServiceImpl extends ServiceImpl<SysRoleMenuMapper, SysRoleMenu> implements SysRoleMenuService {

    private static final Set<String> PROFILE_PERMISSIONS = Set.of("sys_user_profile", "sys_user_profile_edit");
    private static final Set<String> MESSAGE_PATHS = Set.of(
            "/message/station-letter/index", "/message/announcement/index");

    private final CacheManager cacheManager;

    private final SysMenuMapper sysMenuMapper;

    private final SysRoleMapper sysRoleMapper;

    private final AdminRoleGuard adminRoleGuard;

    private final PlatAuthorizationVersionService versionService;

    @Override
    @Transactional(rollbackFor = {Exception.class})
    public Boolean saveRoleMenus(Integer roleId, String menuIds) {
        // 先锁定授权目标，再按菜单 ID 顺序读取最新配置，避免并发删角色或删菜单后重新写入失效关联。
        if (roleId == null || sysRoleMapper.selectOne(Wrappers.<SysRole>lambdaQuery()
                .select(SysRole::getRoleId)
                .eq(SysRole::getRoleId, roleId)
                .last("FOR UPDATE")) == null) {
            throw new ServiceException("角色不存在或已删除");
        }
        List<SysMenu> menus = this.sysMenuMapper.selectList(Wrappers.<SysMenu>lambdaQuery()
                .select(SysMenu::getMenuId, SysMenu::getParentId, SysMenu::getPlatform,
                        SysMenu::getType, SysMenu::getPath, SysMenu::getPermission)
                .orderByAsc(SysMenu::getMenuId)
                .last("FOR UPDATE"));
        Set<Long> activeIds = new HashSet<>();
        Set<String> registeredPermissions = new HashSet<>();
        Set<Integer> profileIds = new LinkedHashSet<>();
        Map<Long, SysMenu> pagesById = new LinkedHashMap<>();
        for (SysMenu menu : menus) {
            activeIds.add(menu.getMenuId());
            if (!"admin".equals(menu.getPlatform())) {
                continue;
            }
            if (menu.getPermission() != null && PROFILE_PERMISSIONS.contains(menu.getPermission())) {
                registeredPermissions.add(menu.getPermission());
                profileIds.add(Math.toIntExact(menu.getMenuId()));
            }
            if (MenuTypeEnum.LEFT_MENU.getType().equals(menu.getType())) {
                pagesById.put(menu.getMenuId(), menu);
            }
        }
        if (!registeredPermissions.containsAll(PROFILE_PERMISSIONS)) {
            throw new ServiceException("缺少个人中心默认权限，请先在菜单管理登记查看和修改权限");
        }

        Set<Integer> grantedIds = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(menuIds)) {
            for (String id : menuIds.split(",")) {
                grantedIds.add(Integer.valueOf(id.trim()));
            }
        }
        grantedIds.addAll(profileIds);

        // 所有角色保留消息查看入口及上级目录，不自动授予新增、编辑和删除按钮。
        for (SysMenu page : pagesById.values()) {
            if (StrUtil.isBlank(page.getPath()) || !MESSAGE_PATHS.contains(page.getPath())) {
                continue;
            }
            Set<Long> visited = new HashSet<>();
            SysMenu menu = page;
            while (menu != null && visited.add(menu.getMenuId())) {
                grantedIds.add(Math.toIntExact(menu.getMenuId()));
                menu = pagesById.get(menu.getParentId());
            }
        }

        if (grantedIds.stream().anyMatch(id -> !activeIds.contains(id.longValue()))) {
            throw new ServiceException("菜单不存在或已删除，请刷新后重试");
        }
        if (!adminRoleGuard.isAdministratorRole(roleId.longValue())) {
            Set<Long> restricted = ClientMenuPolicy.restrictedIds(menus);
            if (grantedIds.stream().anyMatch(id -> restricted.contains(id.longValue()))) {
                throw new ServiceException("OAuth 客户端菜单和接口权限只能授予系统管理员角色");
            }
        }

        Set<Integer> previousIds = list(Wrappers.<SysRoleMenu>lambdaQuery()
                        .select(SysRoleMenu::getMenuId)
                        .eq(SysRoleMenu::getRoleId, roleId)
                        .last("FOR UPDATE"))
                .stream()
                .map(SysRoleMenu::getMenuId)
                .collect(Collectors.toSet());
        if (previousIds.equals(grantedIds)) {
            return true;
        }

        List<SysRoleMenu> roleMenuList = grantedIds.stream().map(menuId -> {
            SysRoleMenu roleMenu = new SysRoleMenu();
            roleMenu.setRoleId(roleId);
            roleMenu.setMenuId(menuId);
            return roleMenu;
        }).toList();
        this.remove(Wrappers.<SysRoleMenu>lambdaQuery().eq(SysRoleMenu::getRoleId, roleId));
        if (!this.saveBatch(roleMenuList)) {
            throw new ServiceException("角色权限保存失败");
        }
        versionService.changeRolePermissions(List.of(roleId.longValue()));
        new TransactionAwareCacheDecorator(
                Objects.requireNonNull(cacheManager.getCache(CacheConstants.USER_DETAILS)))
                .clear();
        return true;
    }
}
