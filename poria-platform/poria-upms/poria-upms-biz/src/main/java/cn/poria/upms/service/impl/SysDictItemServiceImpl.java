package cn.poria.upms.service.impl;

import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.enums.DictTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.Assert;
import cn.poria.upms.api.entity.SysDict;
import cn.poria.upms.api.entity.SysDictItem;
import cn.poria.upms.mapper.SysDictItemMapper;
import cn.poria.upms.mapper.SysDictMapper;
import cn.poria.upms.service.SysDictItemService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@RequiredArgsConstructor
@Service
public class SysDictItemServiceImpl extends ServiceImpl<SysDictItemMapper, SysDictItem> implements SysDictItemService {

    private final SysDictMapper sysDictMapper;
    private final CacheManager cacheManager;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean save(SysDictItem item) {
        SysDict dict = lockDict(item.getDictId());
        item.setType(dict.getType());
        if (!super.save(item)) {
            return false;
        }
        evictDictItems(dict.getType());
        return true;
    }

    @Override
    @CacheEvict(value = CacheConstants.DICT_DETAILS, allEntries = true, condition = "#result")
    public boolean removeDictItem(String id) {
        SysDictItem dictItem = Assert.notNull(this.getById(id), "字典项不存在或已删除");
        SysDict dict = Assert.notNull(this.sysDictMapper.selectById(dictItem.getDictId()), "字典不存在或已删除");
        if (DictTypeEnum.SYSTEM.getType().equals(dict.getSystem())) {
            throw new ServiceException("系统内置字典项目不能删除");
        }
        return this.removeById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateDictItem(SysDictItem item) {
        SysDict dict = lockDict(item.getDictId());
        if (DictTypeEnum.SYSTEM.getType().equals(dict.getSystem())) {
            throw new ServiceException("系统内置字典项目不能修改");
        }
        item.setType(dict.getType());
        if (!this.update(item, Wrappers.<SysDictItem>lambdaUpdate()
                .eq(SysDictItem::getId, item.getId())
                .eq(SysDictItem::getDictId, dict.getId()))) {
            return false;
        }
        evictDictItems(dict.getType());
        return true;
    }

    // 与字典改名共用同一行锁，避免旧表单把原类型写回字典项。
    private SysDict lockDict(String dictId) {
        SysDict dict = sysDictMapper.selectOne(Wrappers.<SysDict>lambdaQuery()
                .eq(SysDict::getId, dictId)
                .last("FOR UPDATE"));
        if (dict == null) {
            throw new ServiceException("字典不存在");
        }
        return dict;
    }

    private void evictDictItems(String type) {
        new TransactionAwareCacheDecorator(
                Objects.requireNonNull(cacheManager.getCache(CacheConstants.DICT_DETAILS))).evict(type);
    }

    @Override
    public SysDictItem findDictItem(String dictCode, String value) {
        SysDict dict = this.sysDictMapper.selectOne(new LambdaQueryWrapper<SysDict>().eq(SysDict::getType, dictCode));
        if (dict == null) {
            return null;
        }
        return this.getOne(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getDictId, dict.getId())
                .eq(SysDictItem::getValue, value));
    }
}
