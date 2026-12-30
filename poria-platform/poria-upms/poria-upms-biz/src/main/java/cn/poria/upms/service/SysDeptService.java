package cn.poria.upms.service;

import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysDept;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/** 管理部门层级。以 Inner 结尾的写操作由内部接口校验调用来源，不依赖管理端登录态。 */
public interface SysDeptService extends IService<SysDept> {

    List<DeptTree> selectTree();

    /** 在指定部门及其下级中构建当前用户可见的部门树。 */
    List<DeptTree> selectTree(Long departId);

    /** 查询可选的上级部门。仅拥有全部部门权限时返回虚拟顶级节点。 */
    List<DeptTree> selectParentOptions();

    SysDept saveDept(SysDept sysDept);

    /** 删除部门前检查直属下级和关联用户，存在任一关联时拒绝删除。 */
    Boolean removeDeptById(Long id);

    /** 修改部门并在更换上级时迁移整个分支，未传上级 ID 时保留原层级。 */
    Boolean updateDeptById(SysDept sysDept);

    SysDept saveDeptInner(SysDept sysDept);

    Boolean removeDeptByIdInner(Long id);

    Boolean updateDeptByIdInner(SysDept sysDept);

    /** 从当前部门开始向上查找所属机构。 */
    SysDept getOrgByDeptId(Long deptId);

    /** 查询本部门及所有有效下级部门的 ID，不经过 DataScope。 */
    List<Long> getDeptIdsWithChildren(Long deptId);
}
