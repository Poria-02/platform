package cn.poria.common.data.datascope;

import cn.poria.common.core.constant.enums.DataScopeTypeEnum;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** 当前用户所有有效角色允许访问的部门并集，独立于接口权限。 */
public final class DepartmentScope {

    private boolean allDepartments;
    private final Set<Long> departmentIds = new LinkedHashSet<>();

    /** 同一次权限计算中，多个角色指向同一部门时只展开一次。 */
    private final Set<Long> expandedDepartments = new HashSet<>();

    public boolean isAllDepartments() {
        return allDepartments;
    }

    public Set<Long> getDepartmentIds() {
        return Collections.unmodifiableSet(departmentIds);
    }

    public boolean allows(Long departmentId) {
        return allDepartments || departmentIds.contains(departmentId);
    }

    public void addRole(Integer dsType, String dsScope, Long ownDepartment,
            Function<Long, List<Long>> departmentsWithChildren) {
        DataScopeTypeEnum type = DataScopeTypeEnum.fromType(dsType);
        if (allDepartments || type == null) {
            return;
        }
        switch (type) {
            case ALL -> {
                allDepartments = true;
                departmentIds.clear();
            }
            case CUSTOM -> addCustomDepartments(dsScope);
            case OWN_LEVEL -> {
                if (ownDepartment != null && ownDepartment > 0) {
                    departmentIds.add(ownDepartment);
                }
            }
            case DEPT_LEVEL -> {
                if (ownDepartment == null || ownDepartment <= 0 || !expandedDepartments.add(ownDepartment)) {
                    return;
                }
                List<Long> departments = departmentsWithChildren.apply(ownDepartment);
                if (departments != null) {
                    departments.stream().filter(id -> id != null && id > 0).forEach(departmentIds::add);
                }
            }
        }
    }

    /** 筛选条件只取交集。即使角色可见全部部门，指定了无效部门也不能放开查询。 */
    void restrictTo(Set<Long> requested) {
        if (allDepartments) {
            allDepartments = false;
            requested.stream().filter(id -> id != null && id > 0).forEach(departmentIds::add);
        } else {
            departmentIds.retainAll(requested);
        }
    }

    private void addCustomDepartments(String dsScope) {
        if (dsScope == null || dsScope.isBlank()) {
            return;
        }
        Set<Long> ids = new LinkedHashSet<>();
        try {
            for (String part : dsScope.split(",", -1)) {
                long id = Long.parseLong(part.trim());
                if (id <= 0) {
                    return;
                }
                ids.add(id);
            }
        } catch (NumberFormatException ex) {
            return;
        }
        departmentIds.addAll(ids);
    }
}
