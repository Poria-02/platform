package cn.poria.upms.service;

import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysDept;
import com.baomidou.mybatisplus.extension.service.IService;
import java.util.List;

public interface SysDeptService extends IService<SysDept> {

   List<DeptTree> selectTree();

   List<DeptTree> selectTree(Long departId);

   List<DeptTree> selectParentOptions();

   SysDept saveDept(SysDept sysDept);

   Boolean removeDeptById(Long id);

   Boolean updateDeptById(SysDept sysDept);

   /** 仅供经过 @Inner 鉴权的服务调用，不依赖管理台登录态。 */
   SysDept saveDeptInner(SysDept sysDept);

   Boolean removeDeptByIdInner(Long id);

   Boolean updateDeptByIdInner(SysDept sysDept);

   SysDept getOrgByDeptId(Long deptId);

   /** 查询本部门及所有有效下级部门ID，不经过 DataScope。 */
   List<Long> getDeptIdsWithChildren(Long deptId);
}
