package cn.poria.upms.mapper;

import cn.poria.upms.api.entity.SysDeptRelation;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface SysDeptRelationMapper extends BaseMapper<SysDeptRelation> {

    /** 清除该部门作为祖先或后代的所有关联。 */
    void deleteDeptRelationsById(Long id);

    /** 移动分支时重建与上级部门的关联，保留分支内部的祖先关系。 */
    void updateDeptRelations(SysDeptRelation deptRelation);
}
