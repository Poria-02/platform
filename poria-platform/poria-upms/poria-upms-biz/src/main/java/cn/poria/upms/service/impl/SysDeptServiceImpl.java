package cn.poria.upms.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.data.datascope.DataScope;
import cn.poria.common.data.datascope.DataScopeHandle;
import cn.poria.upms.api.dto.DeptTree;
import cn.poria.upms.api.entity.SysDept;
import cn.poria.upms.api.entity.SysDeptRelation;
import cn.poria.upms.api.util.TreeUtil;
import cn.poria.upms.mapper.SysDeptMapper;
import cn.poria.upms.service.SysDeptRelationService;
import cn.poria.upms.service.SysDeptService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
@Slf4j
public class SysDeptServiceImpl extends ServiceImpl<SysDeptMapper, SysDept> implements SysDeptService {

    private final SysDeptRelationService sysDeptRelationService;

    @Resource
    private DataScopeHandle dataScopeHandle;

    @Override
    @Transactional(readOnly = true)
    public List<DeptTree> selectParentOptions() {
        DataScope scope = new DataScope();
        List<SysDept> departments = this.baseMapper.listDepts(scope);
        if (!scope.isAllDepartments() && scope.getResolvedDeptList().isEmpty()) {
            return List.of();
        }
        List<DeptTree> tree = getDeptTree(departments);
        if (!scope.isAllDepartments()) {
            return tree;
        }
        DeptTree root = new DeptTree();
        root.setId(0L);
        root.setName("顶级部门");
        tree.forEach(root::add);
        return List.of(root);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysDept saveDept(SysDept dept) {
        return saveDept(dept, new DataScope());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public SysDept saveDeptInner(SysDept dept) {
        return saveDept(dept, null);
    }

    private SysDept saveDept(SysDept dept, DataScope scope) {
        checkParent(dept.getParentId(), scope);
        SysDept sysDept = new SysDept();
        BeanUtils.copyProperties(dept, sysDept, "deptId", "delFlag");
        sysDept.setDelFlag(CommonConstants.STATUS_NORMAL);
        if (!this.save(sysDept)) {
            throw new ServiceException("部门新增失败");
        }
        this.sysDeptRelationService.insertDeptRelation(sysDept);
        return sysDept;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean removeDeptById(Long id) {
        return removeDeptById(id, new DataScope());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean removeDeptByIdInner(Long id) {
        return removeDeptById(id, null);
    }

    private Boolean removeDeptById(Long id, DataScope scope) {
        lockDepartment(id, scope);
        if (this.baseMapper.lockChildDept(id) != null) {
            throw new ServiceException("部门存在下级，请先调整下级部门");
        }
        if (this.baseMapper.lockDeptUser(id) != null) {
            throw new ServiceException("部门存在关联用户，请先调整用户所属部门");
        }
        if (!this.removeById(id)) {
            throw new ServiceException("部门删除失败");
        }
        this.sysDeptRelationService.deleteAllDeptRealtion(id);
        return Boolean.TRUE;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateDeptById(SysDept sysDept) {
        return updateDeptById(sysDept, new DataScope());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateDeptByIdInner(SysDept sysDept) {
        return updateDeptById(sysDept, null);
    }

    private Boolean updateDeptById(SysDept dept, DataScope scope) {
        SysDept current = lockDepartment(dept.getDeptId(), scope);
        Long parentId = dept.getParentId();
        // 未提交上级时只修改资料。原上级不可见也不影响本部门改名。
        boolean moving = parentId != null && !parentId.equals(Objects.requireNonNullElse(current.getParentId(), 0L));
        if (moving) {
            checkParent(parentId, scope);
            checkMove(dept.getDeptId(), parentId, scope);
        } else {
            dept.setParentId(current.getParentId());
        }
        dept.setDelFlag(null);
        if (!this.updateById(dept)) {
            throw new ServiceException("部门修改失败");
        }
        if (moving) {
            SysDeptRelation relation = new SysDeptRelation();
            relation.setAncestor(parentId);
            relation.setDescendant(dept.getDeptId());
            this.sysDeptRelationService.updateDeptRealtion(relation);
        }
        return Boolean.TRUE;
    }

    private SysDept lockDepartment(Long id, DataScope scope) {
        if (id == null || id <= 0) {
            throw new ServiceException("请选择有效部门");
        }
        SysDept dept = this.baseMapper.lockDeptForWrite(id, scope);
        if (dept == null || (scope != null && !scope.allows(id))) {
            throw new AccessDeniedException("部门不存在或不在可操作范围内");
        }
        return dept;
    }

    private void checkParent(Long parentId, DataScope scope) {
        if (parentId == null || parentId < 0) {
            throw new ServiceException("请选择有效的上级部门");
        }
        if (parentId > 0) {
            lockDepartment(parentId, scope);
            return;
        }
        // 顶级是虚拟节点，没有可加锁的部门行，直接复用拦截器的数据范围处理器。
        if (scope != null) {
            this.dataScopeHandle.calcScope(scope);
            if (!scope.isAllDepartments()) {
                throw new AccessDeniedException("只有全部数据权限可以设置顶级部门");
            }
        }
    }

    /** 移动会重建整个分支的关系，不能只核对界面可见的下级。 */
    private void checkMove(Long deptId, Long parentId, DataScope scope) {
        Set<Long> branch = new HashSet<>();
        List<Long> level = List.of(deptId);
        while (!level.isEmpty()) {
            for (Long id : level) {
                if (id.equals(parentId) || !branch.add(id)) {
                    throw new ServiceException("上级部门不能是自身或下级部门");
                }
                if (scope != null && !scope.allows(id)) {
                    throw new AccessDeniedException("存在不在可操作范围内的下级部门，不能移动");
                }
            }
            List<SysDept> children = this.list(Wrappers.<SysDept>lambdaQuery()
                    .select(SysDept::getDeptId).in(SysDept::getParentId, level)
                    .orderByAsc(SysDept::getDeptId).last("FOR UPDATE"));
            level = children.stream().map(SysDept::getDeptId).toList();
        }
        List<SysDeptRelation> relations = this.sysDeptRelationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                .eq(SysDeptRelation::getAncestor, deptId).last("FOR UPDATE"));
        Set<Long> descendants = relations.stream().map(SysDeptRelation::getDescendant).collect(Collectors.toSet());
        if (!branch.equals(descendants)) {
            throw new ServiceException("部门层级与关联记录不一致，无法移动");
        }
    }

    public SysDept getOrgByDeptId(Long deptId) {
        return this.baseMapper.getOrgByDeptId(deptId);
    }

    @Override
    public List<Long> getDeptIdsWithChildren(Long deptId) {
        if (deptId == null || deptId <= 0 || getById(deptId) == null) {
            return List.of();
        }
        Set<Long> ids = new LinkedHashSet<>();
        ids.add(deptId);
        sysDeptRelationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                        .eq(SysDeptRelation::getAncestor, deptId)).stream()
                .map(SysDeptRelation::getDescendant)
                .filter(id -> id != null && id > 0)
                .forEach(ids::add);
        // 普通查询会排除已删除部门，参数中不传入 DataScope。
        return listByIds(ids).stream().map(SysDept::getDeptId).toList();
    }

    public List<DeptTree> selectTree() {
        return this.getDeptTree(this.baseMapper.listDepts(new DataScope()));
    }

    public List<DeptTree> selectTree(Long departId) {
        DataScope dataScope = new DataScope();
        dataScope.getDeptList().add(departId);
        List<SysDeptRelation> list = this.sysDeptRelationService.list(Wrappers.<SysDeptRelation>lambdaQuery()
                .eq(SysDeptRelation::getAncestor, departId));
        if (CollectionUtil.isNotEmpty(list)) {
            dataScope.getDeptList().addAll(list.stream().map(SysDeptRelation::getDescendant).toList());
        }

        return this.getDeptTree(this.baseMapper.listDepts(dataScope));
    }

    private List<DeptTree> getDeptTree(List<SysDept> depts) {
        List<DeptTree> treeList = depts.stream()
                .filter((dept) -> !dept.getDeptId().equals(dept.getParentId()))
                .sorted(Comparator.comparingInt(SysDept::getSort))
                .map((dept) -> {
                    DeptTree node = new DeptTree();
                    node.setId(dept.getDeptId());
                    node.setParentId(dept.getParentId());
                    node.setName(dept.getName());
                    return node;
                })
                .collect(Collectors.toList());
        log.info("treeList:{}", treeList);
        return TreeUtil.build(treeList);
    }
}
