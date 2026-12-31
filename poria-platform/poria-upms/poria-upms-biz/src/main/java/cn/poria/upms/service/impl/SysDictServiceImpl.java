package cn.poria.upms.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.constant.CommonConstants;
import cn.poria.common.core.constant.enums.DictTypeEnum;
import cn.poria.common.core.exception.ServiceException;
import cn.poria.common.core.util.Assert;
import cn.poria.upms.api.entity.SysDict;
import cn.poria.upms.api.entity.SysDictItem;
import cn.poria.upms.api.vo.request.dict.ExportDictModel;
import cn.poria.upms.api.vo.response.dict.SysDictVO;
import cn.poria.upms.mapper.SysDictMapper;
import cn.poria.upms.service.SysDictItemService;
import cn.poria.upms.service.SysDictService;
import cn.poria.upms.util.DictFileUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.transaction.TransactionAwareCacheDecorator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@RequiredArgsConstructor
@Service
@Slf4j
public class SysDictServiceImpl extends ServiceImpl<SysDictMapper, SysDict> implements SysDictService {

    private final SysDictItemService sysDictItemService;
    private final CacheManager cacheManager;

    @Override
    @CacheEvict(value = CacheConstants.DICT_DETAILS, allEntries = true)
    @Transactional(rollbackFor = {Exception.class})
    public boolean removeDict(String id) {
        SysDict dict = Assert.notNull(this.getById(id), "字典不存在或已删除");
        if (DictTypeEnum.SYSTEM.getType().equals(dict.getSystem())) {
            throw new ServiceException("系统内置字典不能删除");
        }
        boolean removed = this.removeById(id);
        Assert.isTrue(removed, "字典不存在或已删除");
        LambdaQueryWrapper<SysDictItem> items = Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getDictId, id);
        if (!this.sysDictItemService.remove(items)) {
            Assert.isFalse(this.sysDictItemService.exists(items), "字典项删除失败");
        }
        return removed;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateDict(SysDict dict) {
        SysDict current = this.getOne(Wrappers.<SysDict>lambdaQuery()
                .eq(SysDict::getId, dict.getId())
                .last("FOR UPDATE"));
        if (current == null) {
            throw new ServiceException("字典不存在");
        }
        if (DictTypeEnum.SYSTEM.getType().equals(current.getSystem())) {
            throw new ServiceException("系统内置字典不能修改");
        }
        String oldType = current.getType();
        String newType = dict.getType();
        if (Objects.equals(oldType, newType)) {
            return this.updateById(dict);
        }
        if (this.exists(Wrappers.<SysDict>lambdaQuery()
                .eq(SysDict::getType, newType)
                .ne(SysDict::getId, current.getId()))) {
            throw new ServiceException("字典类型已存在");
        }
        if (!this.updateById(dict)) {
            return false;
        }

        // 管理页按字典 ID 查询，业务下拉框按字典项的类型查询。
        boolean updated = sysDictItemService.update(Wrappers.<SysDictItem>lambdaUpdate()
                .eq(SysDictItem::getDictId, current.getId())
                .set(SysDictItem::getType, newType));
        if (!updated && sysDictItemService.exists(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getDictId, current.getId()))) {
            throw new ServiceException("同步字典项类型失败");
        }
        TransactionAwareCacheDecorator cache = new TransactionAwareCacheDecorator(
                Objects.requireNonNull(cacheManager.getCache(CacheConstants.DICT_DETAILS)));
        if (oldType != null) {
            cache.evict(oldType);
        }
        cache.evict(newType);
        return true;
    }

    @Override
    public void exportDict(ExportDictModel exportDictModel, HttpServletResponse response) throws IOException {
        List<String> types = exportDictModel.getDictTypes();
        List<SysDict> dict = this.list(new LambdaQueryWrapper<SysDict>()
                .in(types != null && !types.isEmpty(), SysDict::getType, types)
                .eq(SysDict::getDelFlag, CommonConstants.STATUS_NORMAL)
                .orderByAsc(SysDict::getType));
        List<String> ids = dict.stream().map(SysDict::getId).toList();
        List<SysDictItem> dictItem = ids.isEmpty() ? List.of() : this.sysDictItemService.list(
                new LambdaQueryWrapper<SysDictItem>()
                        .in(SysDictItem::getDictId, ids)
                        .eq(SysDictItem::getDelFlag, CommonConstants.STATUS_NORMAL)
                        .orderByAsc(SysDictItem::getSort, SysDictItem::getId));
        this.getFile(dict, dictItem, response);
    }

    private void getFile(List<SysDict> dict, List<SysDictItem> dictItem,
            HttpServletResponse response) throws IOException {
        List<SysDictVO> vos = dict.stream().map((info) -> {
            SysDictVO sysDictVo = new SysDictVO();
            BeanUtil.copyProperties(info, sysDictVo);
            ArrayList<SysDictItem> list = new ArrayList<>();

            for (SysDictItem item : dictItem) {
                if (Objects.equals(item.getDictId(), info.getId())) {
                    list.add(item);
                }
            }

            sysDictVo.setItems(list);
            return sysDictVo;
        }).collect(Collectors.toList());
        DictFileUtil.write(vos, "dict", response);
    }

    @Override
    @Transactional(rollbackFor = {Exception.class})
    @CacheEvict(value = CacheConstants.DICT_DETAILS, allEntries = true)
    public void importDict(MultipartFile file) throws IOException {
        List<SysDictVO> dicts = DictFileUtil.read(file, "dict", SysDictVO.class);
        Set<String> types = new HashSet<>();
        for (SysDictVO info : dicts) {
            if (StrUtil.isBlank(info.getType()) || !types.add(info.getType())) {
                throw new ServiceException("字典类型不能为空或重复");
            }
            if (StrUtil.isBlank(info.getSystem())) {
                info.setSystem(DictTypeEnum.BIZ.getType());
            }
            if (!DictTypeEnum.SYSTEM.getType().equals(info.getSystem())
                    && !DictTypeEnum.BIZ.getType().equals(info.getSystem())) {
                throw new ServiceException("字典 " + info.getType() + " 的系统标记无效");
            }
            Set<String> values = new HashSet<>();
            if (info.getItems() == null) {
                info.setItems(List.of());
            }
            for (SysDictItem item : info.getItems()) {
                if (item == null || StrUtil.isBlank(item.getValue()) || StrUtil.isBlank(item.getLabel())
                        || !values.add(item.getValue())) {
                    throw new ServiceException("字典 " + info.getType() + " 的字典项名称、值不能为空，值不能重复");
                }
            }
        }

        for (SysDictVO info : dicts) {
            SysDict existing = this.getOne(Wrappers.<SysDict>lambdaQuery()
                    .eq(SysDict::getType, info.getType()));
            SysDict dict = new SysDict();
            BeanUtil.copyProperties(info, dict, "id", "delFlag");
            dict.setId(existing == null ? null : existing.getId());
            dict.setDelFlag(CommonConstants.STATUS_NORMAL);
            if (!this.saveOrUpdate(dict)) {
                throw new ServiceException("保存字典失败：" + info.getType());
            }
            this.sysDictItemService.remove(Wrappers.<SysDictItem>lambdaQuery()
                    .eq(SysDictItem::getDictId, dict.getId()));
            List<SysDictItem> items = new ArrayList<>();
            for (SysDictItem source : info.getItems()) {
                SysDictItem item = new SysDictItem();
                BeanUtil.copyProperties(source, item, "id", "dictId", "type", "delFlag");
                item.setDictId(dict.getId());
                item.setType(dict.getType());
                item.setDelFlag(CommonConstants.STATUS_NORMAL);
                items.add(item);
            }
            if (!items.isEmpty() && !this.sysDictItemService.saveBatch(items)) {
                throw new ServiceException("保存字典项失败：" + info.getType());
            }
        }
        log.info("字典导入成功，数量：{}", dicts.size());
    }
}
