package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.constant.enums.MenuTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatRedisOAuth2AuthorizationService;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.dto.MenuTree;
import cn.poria.upms.api.entity.SysMenu;
import cn.poria.upms.api.entity.SysRoleMenu;

import cn.poria.upms.api.util.TreeUtil;
import cn.poria.upms.api.vo.response.menu.MenuVO;
import cn.poria.upms.mapper.SysMenuMapper;
import cn.poria.upms.mapper.SysRoleMapper;
import cn.poria.upms.mapper.SysRoleMenuMapper;
import cn.poria.upms.service.SysMenuService;
import cn.poria.upms.support.AdminRoleGuard;
import cn.poria.upms.support.ClientMenuPolicy;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 按来源角色过滤菜单与按钮，再生成登录权限或可见树。菜单维护时同时校验层级和路由。 */
@RequiredArgsConstructor
@Service
public class SysMenuServiceImpl extends ServiceImpl<SysMenuMapper, SysMenu> implements SysMenuService {

    private static final Pattern ROUTE_PATH = Pattern.compile("/?[A-Za-z0-9_-]+(?:/[A-Za-z0-9_-]+)*/?");

    private final SysRoleMenuMapper sysRoleMenuMapper;

    private final SysRoleMapper sysRoleMapper;

    private final AdminRoleGuard adminRoleGuard;

    private final PlatRedisOAuth2AuthorizationService authorizationService;

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MenuVO> findMenuByRoleId(Long roleId, String platform) {
        return roleId == null ? List.of() : findMenusByRoleIds(List.of(roleId), platform);
    }

    /** 登录时读取当前角色授权，受限菜单与授权关联使用同一数据库快照。 */
    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MenuVO> findMenusByRoleIds(List<Long> roleIds, String platform) {
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<Long> adminRoleIds = sysRoleMapper.listAdminRoleIds(AdminRoleGuard.ROLE_CODE, false);
        return findMenusByRoleIds(roleIds, platform, adminRoleIds);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<MenuTree> getUserMenu(String type, Long parentId, String platform) {
        AdminRoleGuard.Access access = adminRoleGuard.load(false);
        List<Long> roleIds = SecurityUtils.getRoles().stream()
                .filter(roleId -> access.administrator() || !access.roleIds().contains(roleId))
                .toList();
        if (roleIds.isEmpty()) {
            return List.of();
        }
        List<MenuVO> menus = findMenusByRoleIds(roleIds, platform, access.roleIds());
        return filterMenu(new HashSet<>(menus), type, parentId);
    }

    private List<MenuVO> findMenusByRoleIds(List<Long> roleIds, String platform, List<Long> adminRoleIds) {
        Set<Long> restrictedIds = adminRoleIds.containsAll(roleIds) ? Set.of() : clientMenuIds();
        return this.baseMapper.listMenusByRoleIds(roleIds, platform, adminRoleIds, restrictedIds);
    }

    @Override
    public Set<Long> clientMenuIds() {
        return ClientMenuPolicy.restrictedIds(list(Wrappers.<SysMenu>lambdaQuery()
                .select(SysMenu::getMenuId, SysMenu::getParentId, SysMenu::getPermission, SysMenu::getPath)));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean save(SysMenu sysMenu) {
        sysMenu.setMenuId(null);
        prepareMenu(sysMenu, true, lockMenus());
        return super.save(sysMenu);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.USER_DETAILS, allEntries = true)
    public Boolean updateMenuById(SysMenu sysMenu) {
        List<SysMenu> menus = lockMenus();
        SysMenu previous = prepareMenu(sysMenu, false, menus);
        if (!this.updateById(sysMenu)) {
            return false;
        }
        // 读取实际落库值，避免局部提交或字段更新策略跳过空值时误判权限变化。
        SysMenu saved = getById(previous.getMenuId());
        if (!Objects.equals(previous.getParentId(), saved.getParentId())
                || !Objects.equals(previous.getType(), saved.getType())
                || !Objects.equals(previous.getPlatform(), saved.getPlatform())
                || !StrUtil.nullToEmpty(previous.getPath()).equals(StrUtil.nullToEmpty(saved.getPath()))
                || !StrUtil.nullToEmpty(previous.getPermission()).equals(StrUtil.nullToEmpty(saved.getPermission()))) {
            Set<Long> ids = affectedMenus(menus, saved);
            Set<Long> roles = assignedRoles(ids);
            if (!roles.isEmpty()) {
                authorizationService.changeRolePermissions(roles);
            }
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @CacheEvict(value = CacheConstants.USER_DETAILS, allEntries = true)
    public R removeMenuById(Long id) {
        List<SysMenu> menus = lockMenus();
        if (menus.stream().noneMatch(menu -> menu.getMenuId().equals(id))) {
            throw new ServiceException("菜单不存在或已删除");
        }
        if (menus.stream().anyMatch(menu -> id.equals(menu.getParentId()))) {
            throw new ServiceException("该菜单存在下级，请先移除或调整下级菜单");
        }
        Set<Long> roles = assignedRoles(Set.of(id));
        if (!this.removeById(id)) {
            throw new ServiceException("菜单删除失败");
        }
        this.sysRoleMenuMapper.delete(Wrappers.<SysRoleMenu>lambdaQuery().eq(SysRoleMenu::getMenuId, id));
        if (!roles.isEmpty()) {
            authorizationService.changeRolePermissions(roles);
        }
        return R.ok(true);
    }

    /** 父菜单移动可能改变整个子树的管理员限制，一并处理可见性发生变化的下级按钮。 */
    private Set<Long> affectedMenus(List<SysMenu> menus, SysMenu saved) {
        Set<Long> before = ClientMenuPolicy.restrictedIds(menus);
        Set<Long> after = ClientMenuPolicy.restrictedIds(menus.stream()
                .map(menu -> menu.getMenuId().equals(saved.getMenuId()) ? saved : menu)
                .toList());
        Set<Long> changed = new HashSet<>();
        changed.add(saved.getMenuId());
        before.stream().filter(id -> !after.contains(id)).forEach(changed::add);
        after.stream().filter(id -> !before.contains(id)).forEach(changed::add);
        return changed;
    }

    /** 在删除关联前读取并锁定当前授权来源，按角色去重后再更新权限版本。 */
    private Set<Long> assignedRoles(Set<Long> menuIds) {
        return sysRoleMenuMapper.selectList(Wrappers.<SysRoleMenu>lambdaQuery()
                        .select(SysRoleMenu::getRoleId).in(SysRoleMenu::getMenuId, menuIds)
                        .orderByAsc(SysRoleMenu::getRoleId).last("FOR UPDATE"))
                .stream().map(link -> link.getRoleId().longValue()).collect(Collectors.toSet());
    }

    /** 菜单写入使用同一顺序加锁，避免并发移动成环或删除时新增下级。 */
    private List<SysMenu> lockMenus() {
        return this.list(Wrappers.<SysMenu>lambdaQuery()
                .select(SysMenu::getMenuId, SysMenu::getParentId, SysMenu::getType, SysMenu::getPlatform,
                        SysMenu::getPath, SysMenu::getSort, SysMenu::getPermission)
                .orderByAsc(SysMenu::getMenuId).last("FOR UPDATE"));
    }

    private SysMenu prepareMenu(SysMenu menu, boolean creating, List<SysMenu> menus) {
        if (Arrays.stream(MenuTypeEnum.values()).noneMatch(type -> type.getType().equals(menu.getType()))) {
            throw new ServiceException("请选择有效的菜单类型");
        }
        Map<Long, SysMenu> byId = menus.stream().collect(Collectors.toMap(SysMenu::getMenuId, item -> item));
        SysMenu current = byId.get(menu.getMenuId());
        if (!creating && current == null) {
            throw new ServiceException("菜单不存在或已删除");
        }
        String originalPlatform = current == null ? null : current.getPlatform();
        String platform = StrUtil.blankToDefault(menu.getPlatform(), originalPlatform);
        menu.setPlatform(StrUtil.blankToDefault(platform, "admin").strip());
        menu.setDelFlag(creating ? CommonConstants.STATUS_NORMAL : null);
        if (menu.getSort() == null) {
            menu.setSort(current == null || current.getSort() == null ? 0 : current.getSort());
        }

        boolean button = MenuTypeEnum.BUTTON.getType().equals(menu.getType());
        if (button && CommonConstants.MENU_TREE_ROOT_ID.equals(menu.getParentId())) {
            throw new ServiceException("按钮请选择所属菜单");
        }
        Set<Long> visited = new HashSet<>();
        visited.add(menu.getMenuId());
        Long parentId = menu.getParentId();
        while (!CommonConstants.MENU_TREE_ROOT_ID.equals(parentId)) {
            SysMenu parent = byId.get(parentId);
            if (parent == null || MenuTypeEnum.BUTTON.getType().equals(parent.getType())) {
                throw new ServiceException("上级菜单不存在或为按钮");
            }
            if (!visited.add(parentId)) {
                throw new ServiceException("上级菜单不能是自身或下级，菜单层级不能循环");
            }
            if (!menu.getPlatform().equals(parent.getPlatform())) {
                throw new ServiceException("上级菜单与当前菜单必须属于同一平台");
            }
            parentId = parent.getParentId();
        }
        if (!creating) {
            for (SysMenu child : menus) {
                if (!menu.getMenuId().equals(child.getParentId())) {
                    continue;
                }
                if (button) {
                    throw new ServiceException("存在下级的菜单不能改为按钮");
                }
                if (!menu.getPlatform().equals(child.getPlatform())) {
                    throw new ServiceException("下级菜单与当前菜单必须属于同一平台");
                }
            }
        }
        menu.setPermission(StrUtil.trim(menu.getPermission()));
        if (button) {
            if (StrUtil.isBlank(menu.getPermission())) {
                throw new ServiceException("请填写按钮权限标识");
            }
            menu.setPath("");
            return current;
        }
        String path = StrUtil.trimToEmpty(menu.getPath());
        menu.setPath(path);
        if (path.isEmpty() || "/".equals(path)) {
            if (!Boolean.TRUE.equals(menu.getDirectory())) {
                throw new ServiceException("请填写页面路由，目录可不填路径");
            }
        } else if (StrUtil.startWithAnyIgnoreCase(path, "http://", "https://")) {
            try {
                if (URI.create(path).getHost() == null) {
                    throw new ServiceException("外部链接地址无效");
                }
            } catch (IllegalArgumentException ex) {
                throw new ServiceException("外部链接地址无效");
            }
        } else if (!ROUTE_PATH.matcher(path).matches()) {
            throw new ServiceException("路由只能包含字母、数字、下划线、短横线和路径分隔符");
        }
        byId.put(menu.getMenuId(), menu);
        validateRoutes(menu, byId.values());
        return current;
    }

    /** 与前端一致，按上级路径展开相对路由。移动目录时一并检查受影响的下级。 */
    private void validateRoutes(SysMenu changed, Collection<SysMenu> menus) {
        Map<Long, List<SysMenu>> children = menus.stream()
                .filter(item -> changed.getPlatform().equals(item.getPlatform()) && item.getParentId() != null)
                .filter(item -> !MenuTypeEnum.BUTTON.getType().equals(item.getType()))
                .collect(Collectors.groupingBy(SysMenu::getParentId));
        Deque<SysMenu> pending = new ArrayDeque<>(children.getOrDefault(CommonConstants.MENU_TREE_ROOT_ID, List.of()));
        Map<Long, String> bases = new HashMap<>();
        Set<Long> affected = new HashSet<>();
        Map<String, Boolean> routes = new HashMap<>();
        while (!pending.isEmpty()) {
            SysMenu item = pending.removeFirst();
            boolean checking = item == changed || affected.contains(item.getParentId());
            if (checking) {
                affected.add(item.getMenuId());
            }
            String base = bases.getOrDefault(item.getParentId(), "");
            String path = StrUtil.trimToEmpty(item.getPath());
            if ("/".equals(path)) {
                base = "";
            } else if (ROUTE_PATH.matcher(path).matches()) {
                base = StrUtil.removeSuffix(path.startsWith("/") ? path : base + "/" + path, "/");
                String key = base.toLowerCase(Locale.ROOT);
                if (checking && "/login".equals(key)) {
                    throw new ServiceException("登录地址不能用作菜单路由");
                }
                Boolean previous = routes.putIfAbsent(key, checking);
                if (previous != null && (previous || checking)) {
                    throw new ServiceException("同一平台存在重复路由 " + base);
                }
            }
            bases.put(item.getMenuId(), base);
            pending.addAll(children.getOrDefault(item.getMenuId(), List.of()));
        }
    }

    public List<MenuTree> treeMenu(boolean lazy, Long parentId, String type) {
        return visibleTree(lazy, parentId, type, adminRoleGuard.isAdministrator());
    }

    @Override
    public List<MenuTree> assignableMenus(Long roleId) {
        return visibleTree(false, null, null, adminRoleGuard.isAdministratorRole(roleId));
    }

    private List<MenuTree> visibleTree(boolean lazy, Long parentId, String type, boolean includeClients) {
        Long root = lazy && parentId != null ? parentId : CommonConstants.MENU_TREE_ROOT_ID;
        Set<Long> restricted = includeClients ? Set.of() : clientMenuIds();
        List<SysMenu> menus = list(Wrappers.<SysMenu>lambdaQuery()
                .eq(lazy, SysMenu::getParentId, root)
                .eq(StrUtil.isNotBlank(type), SysMenu::getType, type)
                .notIn(!restricted.isEmpty(), SysMenu::getMenuId, restricted)
                .orderByAsc(SysMenu::getSort));
        return TreeUtil.buildTree(menus, root);
    }

    public List<MenuTree> filterMenu(Set<MenuVO> all, String type, Long parentId) {
        List<MenuTree> menuTreeList = all.stream()
                .filter(this.menuTypePredicate(type))
                .map(MenuTree::new)
                .sorted(Comparator.comparingInt(menu -> Objects.requireNonNullElse(menu.getSort(), 0)))
                .collect(Collectors.toList());
        Long parent = parentId == null ? CommonConstants.MENU_TREE_ROOT_ID : parentId;
        return TreeUtil.build(menuTreeList, parent);
    }

    private Predicate<MenuVO> menuTypePredicate(String type) {
        return (vo) -> {
            if (MenuTypeEnum.TOP_MENU.getDescription().equals(type)) {
                return MenuTypeEnum.TOP_MENU.getType().equals(vo.getType());
            } else {
                return !MenuTypeEnum.BUTTON.getType().equals(vo.getType());
            }
        };
    }
}
