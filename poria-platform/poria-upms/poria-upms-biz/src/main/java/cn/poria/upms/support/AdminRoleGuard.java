package cn.poria.upms.support;

import cn.hutool.core.collection.CollectionUtil;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.mapper.SysRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** 内置管理员角色的身份核验和账号保护。 */
@Component
@RequiredArgsConstructor
public class AdminRoleGuard {

    private static final String ROLE_CODE = "ROLE_ADMIN";

    private final SysRoleMapper roleMapper;

    public static boolean isReservedCode(String code) {
        return code != null && ROLE_CODE.equalsIgnoreCase(code.strip());
    }

    public boolean isAdministrator() {
        return load(false).administrator();
    }

    /** 授权目标是角色而非当前操作人，必须按目标 ID 核对数据库中的有效管理员角色。 */
    public boolean isAdministratorRole(Long roleId) {
        return roleId != null && roleMapper.listAdminRoleIds(ROLE_CODE, false).contains(roleId);
    }

    /** 写入时在同一事务中锁定管理员角色和成员，避免并发操作同时移除最后两名管理员。 */
    public Access load(boolean lockRows) {
        List<Long> roleIds = roleMapper.listAdminRoleIds(ROLE_CODE, lockRows);
        if (roleIds.isEmpty()) {
            return new Access(false, List.of(), Set.of(), null);
        }
        PlatUser principal = SecurityUtils.getUser();
        List<SysRoleMapper.Administrator> members = roleMapper.listAdministrators(roleIds, lockRows);
        Set<Long> users = new HashSet<>();
        Set<Long> active = new HashSet<>();
        boolean administrator = false;
        for (SysRoleMapper.Administrator member : members) {
            users.add(member.userId());
            if (CommonConstants.STATUS_NORMAL.equals(member.lockFlag())) {
                active.add(member.userId());
                if (principal != null && member.userId().toString().equals(principal.getId())
                        && CollectionUtil.isNotEmpty(principal.getRoles())
                        && principal.getRoles().contains(member.roleId().toString())) {
                    administrator = true;
                }
            }
        }
        return new Access(administrator, roleIds, users, active.size() == 1 ? active.iterator().next() : null);
    }

    public record Access(boolean administrator, List<Long> roleIds, Set<Long> users, Long lastUserId) {
        public boolean canEdit(Long userId) {
            return administrator || !users.contains(userId);
        }

        public boolean isLast(Long userId) {
            return lastUserId != null && lastUserId.equals(userId);
        }

        public void checkAssignment(List<Long> roles) {
            if (!administrator && roles != null && !Collections.disjoint(roleIds, roles)) {
                throw new AccessDeniedException("只有系统管理员可以分配管理员角色");
            }
        }

        public void checkEdit(Long userId, List<Long> roles, String lockFlag) {
            if (!canEdit(userId)) {
                throw new AccessDeniedException("只有系统管理员可以维护管理员账号");
            }
            checkAssignment(roles);
            if (isLast(userId) && ((lockFlag != null && !CommonConstants.STATUS_NORMAL.equals(lockFlag))
                    || (roles != null && Collections.disjoint(roleIds, roles)))) {
                throw new ServiceException("不能冻结最后一个启用的管理员或移除其管理员角色");
            }
        }

        public void checkDelete(Long userId) {
            if (!canEdit(userId)) {
                throw new AccessDeniedException("只有系统管理员可以删除管理员账号");
            }
            if (isLast(userId)) {
                throw new ServiceException("不能删除最后一个启用的管理员");
            }
        }
    }
}
