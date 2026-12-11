package cn.poria.common.data.datascope;

import cn.poria.common.core.constant.enums.DataScopeTypeEnum;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** 同一权限下各角色允许访问的部门并集。 */
public final class DepartmentScope {

    private boolean allDepartments;
    private final Set<Long> departmentIds = new LinkedHashSet<>();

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
            case OWN_LEVEL, DEPT_LEVEL -> {
                if (ownDepartment != null && ownDepartment > 0) {
                    if (type == DataScopeTypeEnum.OWN_LEVEL) {
                        departmentIds.add(ownDepartment);
                    } else {
                        departmentsWithChildren.apply(ownDepartment).stream()
                                .filter(id -> id != null && id > 0).forEach(departmentIds::add);
                    }
                }
            }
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
