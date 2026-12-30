package cn.poria.upms.support;

import cn.hutool.core.util.StrUtil;
import cn.poria.upms.api.entity.SysMenu;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 识别管理员专属的 OAuth 客户端菜单和接口权限。按完整菜单层级展开相对路径，
 * 即使普通角色历史上只勾选了某个按钮，查询和授权保存仍能识别它所属的页面。
 */
public final class ClientMenuPolicy {

    private ClientMenuPolicy() {
    }

    public static Set<Long> restrictedIds(List<SysMenu> menus) {
        Map<Long, SysMenu> byId = new HashMap<>();
        menus.forEach(menu -> byId.put(menu.getMenuId(), menu));
        Set<Long> restricted = new HashSet<>();
        for (SysMenu menu : menus) {
            Set<Long> visited = new HashSet<>();
            SysMenu current = menu;
            while (current != null && visited.add(current.getMenuId())) {
                if (restricted.contains(current.getMenuId())
                        || StrUtil.trimToEmpty(current.getPermission()).toLowerCase(Locale.ROOT)
                                .startsWith("sys_client_")
                        || isClientPage(current, byId)) {
                    restricted.addAll(visited);
                    break;
                }
                current = byId.get(current.getParentId());
            }
        }
        return restricted;
    }

    private static boolean isClientPage(SysMenu menu, Map<Long, SysMenu> byId) {
        String path = "";
        Set<Long> visited = new HashSet<>();
        while (menu != null && visited.add(menu.getMenuId())) {
            String segment = StrUtil.trimToEmpty(menu.getPath());
            if (!segment.isEmpty()) {
                path = StrUtil.removeSuffix(segment, "/") + path;
                if (segment.startsWith("/")) {
                    break;
                }
                path = "/" + path;
            }
            menu = byId.get(menu.getParentId());
        }
        return "/admin/client/index".equalsIgnoreCase(path);
    }
}
