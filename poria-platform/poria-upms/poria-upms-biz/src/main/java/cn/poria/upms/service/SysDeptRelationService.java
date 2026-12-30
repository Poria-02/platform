package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysDept;
import cn.poria.upms.api.entity.SysDeptRelation;
import com.baomidou.mybatisplus.extension.service.IService;

/** 维护部门的祖先与后代关系，每个部门也保留一条指向自身的记录。 */
public interface SysDeptRelationService extends IService<SysDeptRelation> {

    /** 新增部门时继承上级的祖先关系，并补上自身关系。 */
    void insertDeptRelation(SysDept sysDept);

    void deleteAllDeptRelation(Long id);

    /** 移动部门时，{@code ancestor} 为新上级 ID，{@code descendant} 为被移动的部门 ID。 */
    void updateDeptRelation(SysDeptRelation relation);
}
