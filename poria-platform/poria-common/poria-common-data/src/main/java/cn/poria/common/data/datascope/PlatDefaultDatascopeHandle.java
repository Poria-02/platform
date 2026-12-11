package cn.poria.common.data.datascope;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.enums.DataScopeTypeEnum;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.entity.SysRole;
import cn.poria.upms.api.feign.RemoteDataScopeService;
import cn.poria.upms.api.feign.RemoteDeptService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.*;

/**
 * 按当前用户的有效角色和部门关系计算可见部门。调用方指定的部门只能收窄该范围。
 */
@Slf4j
@RequiredArgsConstructor
public class PlatDefaultDatascopeHandle implements DataScopeHandle {

    private final RemoteDataScopeService dataScopeService;

    private final RemoteDeptService deptService;

    @Override
    public Boolean calcScope(DataScope dataScope) {

        dataScope.setResolvedDeptList(new ArrayList<>());
        dataScope.setAllDepartments(false);
        PlatUser user = SecurityUtils.getUser();
        Set<String> roleIdList = user == null ? Collections.emptySet() : user.getRoles();
        if (CollectionUtil.isEmpty(roleIdList)) {
            return false;
        }
        R<List<SysRole>> result = dataScopeService.getRoleList(new ArrayList<>(roleIdList));
        if (result == null || !result.isSuccess() || result.getData() == null) {
            return false;
        }
        // 未指定业务动作的旧查询仍沿用原有优先级，避免扩大其可见范围。
        SysRole role = result.getData().stream()
                .filter(Objects::nonNull)
                .filter(item -> roleIdList.contains(String.valueOf(item.getRoleId())))
                .filter(item -> DataScopeTypeEnum.fromType(item.getDsType()) != null)
                .min(Comparator.comparingInt(SysRole::getDsType)).orElse(null);
        if (role == null) {
            return false;
        }
        DepartmentScope granted = new DepartmentScope();
        granted.addRole(role.getDsType(), role.getDsScope(), user.getOrgId(), deptId -> {
            R<List<Long>> body = deptService.getDeptIdsWithChildrenInner(deptId, SecurityConstants.FROM_IN);
            return body != null && body.isSuccess() && body.getData() != null ? body.getData() : List.of();
        });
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
            Long deptId = user.getOrgId();
            if (allDepartments) {
                if (deptId != null && deptId > 0) {
                    allowedDepartments.add(deptId);
                }
                allDepartments = false;
            } else {
                allowedDepartments.removeIf(id -> !id.equals(deptId));
            }
        }
        dataScope.setResolvedDeptList(new ArrayList<>(allowedDepartments));
        dataScope.setAllDepartments(allDepartments);
        return allDepartments && StrUtil.isBlank(dataScope.getUsername());
    }
}
