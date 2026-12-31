package cn.poria.upms.service.impl;

import cn.poria.upms.api.entity.SysDept;
import cn.poria.upms.api.entity.SysDeptRelation;
import cn.poria.upms.mapper.SysDeptRelationMapper;
import cn.poria.upms.service.SysDeptRelationService;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class SysDeptRelationServiceImpl extends ServiceImpl<SysDeptRelationMapper, SysDeptRelation>
        implements SysDeptRelationService {

    @Override
    @Transactional(rollbackFor = {Exception.class})
    public void insertDeptRelation(SysDept sysDept) {
        List<SysDeptRelation> relations = this.list(Wrappers.<SysDeptRelation>lambdaQuery()
                .eq(SysDeptRelation::getDescendant, sysDept.getParentId()));
        if (!relations.isEmpty()) {
            for (SysDeptRelation relation : relations) {
                relation.setDescendant(sysDept.getDeptId());
            }
            this.saveBatch(relations);
        }

        SysDeptRelation own = new SysDeptRelation();
        own.setDescendant(sysDept.getDeptId());
        own.setAncestor(sysDept.getDeptId());
        this.baseMapper.insert(own);
    }

    @Override
    public void deleteAllDeptRelation(Long id) {
        this.baseMapper.deleteDeptRelationsById(id);
    }

    @Override
    public void updateDeptRelation(SysDeptRelation relation) {
        this.baseMapper.updateDeptRelations(relation);
    }
}
