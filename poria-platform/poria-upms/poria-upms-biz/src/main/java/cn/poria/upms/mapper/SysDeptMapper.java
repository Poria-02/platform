package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.entity.SysDept;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysDeptMapper extends BaseMapper<SysDept> {

    /** 查询未删除的部门，实际可见范围由数据权限拦截器计算。 */
    List<SysDept> listDepts(DataScope dataScope);

    /** 按部门关系查询本级及全部有效下级 ID，本级已删除时返回空列表。 */
    List<Long> listDeptIdsWithChildren(@Param("deptId") Long deptId);

    /** 锁定待修改的部门，只读取部门 ID 和原上级 ID。 */
    SysDept lockDeptForWrite(@Param("deptId") Long deptId, @Param("dataScope") DataScope scope);

    /** 删除前锁定一个未删除的直接下级，检查范围包含操作者不可见的部门。 */
    Long lockChildDept(@Param("deptId") Long deptId);

    /** 锁定部门内一名未删除的用户，无关联用户时返回 {@code null}。 */
    Long lockDeptUser(@Param("deptId") Long deptId);

    SysDept getOrgByDeptId(@Param("deptId") Long deptId);
}
