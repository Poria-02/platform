package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.Assert;
import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.constant.DictionaryType;
import cn.poria.upms.api.entity.SysTreeDict;
import cn.poria.upms.api.entity.SysTreeDictItem;
import cn.poria.upms.api.vo.request.treeDict.DictQueryModel;
import cn.poria.upms.mapper.SysTreeDictItemMapper;
import cn.poria.upms.mapper.SysTreeDictMapper;
import cn.poria.upms.service.SysTreeDictService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Optional;

@Service
public class SysTreeDictServiceImpl extends ServiceImpl<SysTreeDictMapper, SysTreeDict> implements SysTreeDictService {

    @Resource
    private SysTreeDictItemMapper treeDictItemMapper;

    @Override
    public Optional<SysTreeDict> findById(String id) {
        return Optional.ofNullable(this.getById(id));
    }

    @Override
    public Optional<SysTreeDict> findUserDictById(String id) {
        return Optional.ofNullable(this.baseMapper.findById(id, new DataScope()));
    }

    @Override
    public Optional<SysTreeDict> findByCode(String code) {
        LambdaQueryWrapper<SysTreeDict> where = Wrappers.lambdaQuery();
        where.eq(SysTreeDict::getCode, code);
        where.last("limit 1");
        return Optional.ofNullable(this.getOne(where));
    }

    @Override
    public IPage<SysTreeDict> page(DictQueryModel queryModel) {
        LambdaQueryWrapper<SysTreeDict> where = Wrappers.lambdaQuery();
        where.like(StrUtil.isNotBlank(queryModel.getCode()), SysTreeDict::getCode, queryModel.getCode());
        where.like(StrUtil.isNotBlank(queryModel.getName()), SysTreeDict::getName, queryModel.getName());
        where.eq(StrUtil.isNotBlank(queryModel.getType()), SysTreeDict::getType, queryModel.getType());
        return this.page(new Page<>(queryModel.getCurrent(), queryModel.getSize()), where);
    }

    @Override
    @Transactional(rollbackFor = {Exception.class})
    @CacheEvict(value = {CacheConstants.TREE_DICT_DETAILS_LIST, CacheConstants.TREE_DICT_DETAILS_TREE,
            CacheConstants.TREE_DICT_DETAILS_CITY}, allEntries = true)
    public boolean removeDictById(String id) {
        LambdaQueryWrapper<SysTreeDictItem> items = Wrappers.<SysTreeDictItem>lambdaQuery()
                .eq(SysTreeDictItem::getDictId, id);
        int deleted = this.treeDictItemMapper.delete(items);
        if (deleted == 0) {
            Assert.isFalse(this.treeDictItemMapper.exists(items), "分级字典项删除失败");
        }
        boolean removed = this.removeById(id);
        Assert.isTrue(removed, "分级字典不存在或已删除");
        return removed;
    }

    @Override
    public List<DictionaryType> getAllType() {
        return DictionaryType.ALL;
    }

    @Override
    public List<SysTreeDictItem> findItems(String dictId, String name) {
        LambdaQueryWrapper<SysTreeDictItem> where = Wrappers.lambdaQuery();
        where.eq(SysTreeDictItem::getDictId, dictId)
                .orderByAsc(SysTreeDictItem::getSort);
        if (!StrUtil.isEmpty(name)) {
            where.likeRight(SysTreeDictItem::getName, name);
        }

        return this.treeDictItemMapper.selectList(where);
    }

    @Override
    public List<SysTreeDictItem> findItemsByPid(String dictId, String pid) {
        LambdaQueryWrapper<SysTreeDictItem> where = Wrappers.lambdaQuery();
        where.eq(SysTreeDictItem::getDictId, dictId);
        where.eq(SysTreeDictItem::getPid, pid);
        where.orderByAsc(SysTreeDictItem::getSort);
        return this.treeDictItemMapper.selectList(where);
    }

    @Override
    public Optional<SysTreeDictItem> findItem(String id) {
        return Optional.ofNullable(this.treeDictItemMapper.selectById(id));
    }

    @Override
    public SysTreeDictItem saveItem(SysTreeDictItem item) {
        item.setIsDelete(0);
        item.setCreateTime(new Date());
        item.setUpdateTime(item.getCreateTime());
        Assert.isTrue(this.treeDictItemMapper.insert(item) > 0, "分级字典项新增失败");
        return item;
    }

    @Override
    public boolean updateItem(SysTreeDictItem item) {
        item.setUpdateTime(new Date());
        return this.treeDictItemMapper.updateById(item) > 0;
    }
}
