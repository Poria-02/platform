package cn.poria.common.data.datascope;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.feign.RemoteDataScopeService;
import cn.poria.upms.api.feign.RemoteDeptService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * 按当前用户的有效角色和部门关系计算可见部门。调用方指定的部门只能收窄该范围。
 */
@Slf4j
@RequiredArgsConstructor
public class PlatDefaultDatascopeHandle implements DataScopeHandle {

    private final Function<PlatUser, List<DepartmentScope.Role>> roleLoader;
    private final Function<Long, List<Long>> departmentsWithChildren;

    public PlatDefaultDatascopeHandle(RemoteDataScopeService dataScopeService, RemoteDeptService deptService) {
        this(user -> {
            R<List<SysRole>> result = dataScopeService.getRoleList(new ArrayList<>(user.getRoles()));
            if (result == null || !result.isSuccess() || result.getData() == null) {
                return List.of();
            }
            return result.getData().stream()
                    .filter(Objects::nonNull)
                    .filter(role -> "0".equals(role.getDelFlag()))
                    .map(role -> new DepartmentScope.Role(role.getRoleId(), role.getDsType(), role.getDsScope(), user.getOrgId()))
                    .toList();
        }, deptId -> {
            R<List<Long>> body = deptService.getDeptIdsWithChildrenInner(deptId, SecurityConstants.FROM_IN);
            return body != null && body.isSuccess() && body.getData() != null ? body.getData() : List.of();
        });
    }

    @Override
    public Boolean calcScope(DataScope dataScope) {
        dataScope.setResolvedDeptList(new ArrayList<>());
        dataScope.setAllDepartments(false);
        PlatUser user = SecurityUtils.getUser();
        if (user == null || CollectionUtil.isEmpty(user.getRoles())) {
            return false;
        }

        // 角色取并集，只认可当前登录身份仍拥有的角色。相同部门的下级只查一次。
        DepartmentScope granted = new DepartmentScope();
        Map<Long, List<Long>> children = new HashMap<>();
        Long ownDepartment = null;
        for (DepartmentScope.Role role : roleLoader.apply(user)) {
            if (role.roleId() == null || !user.getRoles().contains(role.roleId().toString())) {
                continue;
            }
            ownDepartment = role.userDeptId();
            granted.addRole(role.dsType(), role.dsScope(), ownDepartment,
                    deptId -> children.computeIfAbsent(deptId, departmentsWithChildren));
            if (granted.isAllDepartments()) {
                break;
            }
        }

        if (CollectionUtil.isNotEmpty(dataScope.getDeptList())) {
            granted.restrictTo(new LinkedHashSet<>(dataScope.getDeptList()));
        }
        if (Boolean.TRUE.equals(dataScope.getIsOnly())) {
            granted.restrictTo(Collections.singleton(ownDepartment));
        }
        dataScope.setResolvedDeptList(new ArrayList<>(granted.getDepartmentIds()));
        dataScope.setAllDepartments(granted.isAllDepartments());
        return granted.isAllDepartments() && StrUtil.isBlank(dataScope.getUsername());
    }
}
