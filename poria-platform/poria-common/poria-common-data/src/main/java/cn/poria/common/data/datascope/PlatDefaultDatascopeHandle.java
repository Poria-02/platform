package cn.poria.common.data.datascope;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.constant.enums.DataScopeTypeEnum;
import cn.poria.common.core.util.R;
import cn.poria.common.security.service.PlatUser;
import cn.poria.common.security.util.SecurityUtils;
import cn.poria.upms.api.feign.RemoteDataScopeService;
import cn.poria.upms.api.feign.RemoteDeptService;
import cn.poria.upms.api.vo.response.role.RoleScopeVo;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 按当前用户的有效角色和部门关系计算可见部门。调用方指定的部门只能收窄该范围。
 */
@RequiredArgsConstructor
public class PlatDefaultDatascopeHandle implements DataScopeHandle {

    private final Supplier<List<RoleScopeVo>> roleLoader;
    private final Function<Long, List<Long>> departmentsWithChildren;

    public PlatDefaultDatascopeHandle(RemoteDataScopeService dataScopeService, RemoteDeptService deptService) {
        this(() -> {
            R<List<RoleScopeVo>> result = dataScopeService.getCurrentUserScopes();
            return result != null && result.isSuccess() && result.getData() != null ? result.getData() : List.of();
        }, deptId -> {
            R<List<Long>> result = deptService.getDeptIdsWithChildrenInner(deptId, SecurityConstants.FROM_IN);
            return result != null && result.isSuccess() && result.getData() != null ? result.getData() : List.of();
        });
    }

    @Override
    public Boolean calcScope(DataScope dataScope) {
        // 同一对象可能用于多次加锁查询，不能沿用上一次的授权结果。
        dataScope.setResolvedDeptIds(Collections.emptySet());
        dataScope.setAllDepartments(false);
        PlatUser user = SecurityUtils.getUser();
        if (user == null || StrUtil.isBlank(user.getId()) || CollectionUtil.isEmpty(user.getRoles())) {
            return false;
        }

        List<RoleScopeVo> roles = roleLoader.get();
        if (CollectionUtil.isEmpty(roles)) {
            return false;
        }

        // 先确认角色仍属于当前登录身份。存在全部权限时，不再查询任何下级部门。
        List<RoleScopeVo> activeRoles = new ArrayList<>();
        for (RoleScopeVo role : roles) {
            if (role == null || !"0".equals(role.getDelFlag()) || role.getRoleId() == null
                    || !user.getRoles().contains(role.getRoleId().toString())) {
                continue;
            }
            if (DataScopeTypeEnum.fromType(role.getDsType()) == DataScopeTypeEnum.ALL) {
                activeRoles = List.of(role);
                break;
            }
            activeRoles.add(role);
        }

        DepartmentScope granted = new DepartmentScope();
        Long ownDepartment = null;
        for (RoleScopeVo role : activeRoles) {
            ownDepartment = role.getUserDeptId();
            granted.addRole(role.getDsType(), role.getDsScope(), ownDepartment, departmentsWithChildren);
        }

        if (CollectionUtil.isNotEmpty(dataScope.getDeptList())) {
            granted.restrictTo(new LinkedHashSet<>(dataScope.getDeptList()));
        }
        if (Boolean.TRUE.equals(dataScope.getIsOnly())) {
            granted.restrictTo(Collections.singleton(ownDepartment));
        }
        dataScope.setResolvedDeptIds(granted.getDepartmentIds());
        dataScope.setAllDepartments(granted.isAllDepartments());
        return granted.isAllDepartments() && StrUtil.isBlank(dataScope.getUsername());
    }
}
