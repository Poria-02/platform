package cn.poria.common.data.datascope;

import lombok.AccessLevel;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 承载带数据权限的查询条件以及计算得到的可见部门范围。
 *
 * @date 2018/8/30
 */
@Data
public class DataScope {

    /** 查询结果中的部门字段。 */
    private String scopeDeptName = "dept_id";

    /** 按用户名筛选时使用的字段。 */
    private String scopeUserName = "create_by";

    /** 调用方指定的部门，只能收窄当前用户的权限范围。 */
    private List<Long> deptList = new ArrayList<>();

    /** 在可见部门内进一步筛选的用户名。 */
    private String username;

    /** 是否只查询本部门。 */
    private Boolean isOnly = false;

    /** 查询明细或统计可见记录数。 */
    private DataScopeFuncEnum func = DataScopeFuncEnum.ALL;

    /** 处理器每次查询重新计算。写操作和 SQL 过滤共用同一组部门。 */
    @Getter(AccessLevel.PACKAGE)
    @Setter(AccessLevel.PACKAGE)
    private Set<Long> resolvedDeptIds = Collections.emptySet();

    private boolean allDepartments;

    /** 保留原有列表接口，调用方修改返回值不会改变授权结果。 */
    public List<Long> getResolvedDeptList() {
        return new ArrayList<>(resolvedDeptIds);
    }

    public void setResolvedDeptList(List<Long> deptIds) {
        resolvedDeptIds = deptIds == null ? Collections.emptySet() : new LinkedHashSet<>(deptIds);
    }

    /** 写操作复用查询时已解析的范围，未经过权限计算时默认拒绝。 */
    public boolean allows(Long deptId) {
        return allDepartments || resolvedDeptIds.contains(deptId);
    }

    public static DataScope of() {
        return new DataScope();
    }

    public DataScope deptIds(List<Long> deptIds) {
        this.deptList = deptIds;
        return this;
    }

    public DataScope only(boolean isOnly) {
        this.isOnly = isOnly;
        return this;
    }

    public DataScope func(DataScopeFuncEnum func) {
        this.func = func;
        return this;
    }
}
