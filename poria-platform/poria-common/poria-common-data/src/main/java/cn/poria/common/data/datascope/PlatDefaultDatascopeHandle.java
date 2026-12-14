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

import java.util.*;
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
        Set<String> roleIdList = user == null ? Collections.emptySet() : user.getRoles();
        if (CollectionUtil.isEmpty(roleIdList)) {
            return false;
        }
        List<DepartmentScope.Role> roles = roleLoader.apply(user);
        DepartmentScope granted = new DepartmentScope();
        Long ownDepartment = null;
        Map<Long, List<Long>> children = new HashMap<>();
        for (DepartmentScope.Role role : roles) {
            if (role.roleId() == null || !roleIdList.contains(role.roleId().toString())) {
                continue;
            }
            ownDepartment = role.userDeptId();
            granted.addRole(role.dsType(), role.dsScope(), ownDepartment,
                    deptId -> children.computeIfAbsent(deptId, departmentsWithChildren));
            if (granted.isAllDepartments()) {
                break;
            }
        }
        boolean allDepartments = granted.isAllDepartments();
        Set<Long> allowedDepartments = new LinkedHashSet<>(granted.getDepartmentIds());
        // 查询部门是筛选条件，只能与账号允许的范围取交集。
        if (CollectionUtil.isNotEmpty(dataScope.getDeptList())) {
            Set<Long> requestedDepartments = new LinkedHashSet<>();
            dataScope.getDeptList().stream().filter(id -> id != null && id > 0).forEach(requestedDepartments::add);
            if (allDepartments) {
                allowedDepartments.addAll(requestedDepartments);
                allDepartments = false;
            } else {
                allowedDepartments.retainAll(requestedDepartments);
            }
        }
        if (Boolean.TRUE.equals(dataScope.getIsOnly())) {
            if (allDepartments) {
                if (ownDepartment != null && ownDepartment > 0) {
                    allowedDepartments.add(ownDepartment);
                }
                allDepartments = false;
            } else {
                allowedDepartments.retainAll(Collections.singleton(ownDepartment));
            }
        }
        dataScope.setResolvedDeptList(new ArrayList<>(allowedDepartments));
        dataScope.setAllDepartments(allDepartments);
        return allDepartments && StrUtil.isBlank(dataScope.getUsername());
    }
}
