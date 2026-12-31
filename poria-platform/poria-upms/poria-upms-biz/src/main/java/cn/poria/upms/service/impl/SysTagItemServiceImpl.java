package cn.poria.upms.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.constant.CacheConstants;
import cn.poria.common.core.util.Assert;
import cn.poria.upms.api.entity.SysTag;
import cn.poria.upms.api.entity.SysTagItem;
import cn.poria.upms.mapper.SysTagItemMapper;
import cn.poria.upms.service.SysTagItemService;
import cn.poria.upms.service.SysTagService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import jakarta.annotation.Resource;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class SysTagItemServiceImpl extends ServiceImpl<SysTagItemMapper, SysTagItem> implements SysTagItemService {

    @Resource
    private SysTagService tagService;

    @Override
    public List<SysTagItem> selectByKeys(String tagKey) {
        SysTag tag = this.tagService.selectByKey(tagKey);
        Assert.notNull(tag, "标签{}分类不存在", tagKey);
        return this.list(new LambdaQueryWrapper<SysTagItem>().eq(SysTagItem::getTagId, tag.getId()));
    }

    @Override
    @CacheEvict(value = CacheConstants.TAG_ITEMS, allEntries = true)
    public SysTagItem saveTagItem(SysTagItem sysTagItem) {
        Assert.isNull(this.selectByTagIdAndValue(sysTagItem.getTagId(), sysTagItem.getValue()),
                "标签值:{}已存在", sysTagItem.getValue());
        Assert.isTrue(this.save(sysTagItem), "标签项新增失败");
        return sysTagItem;
    }

    @Override
    @CacheEvict(value = CacheConstants.TAG_ITEMS, allEntries = true, condition = "#result")
    public boolean updateTagItem(SysTagItem sysTagItem) {
        SysTagItem local = this.getById(sysTagItem.getId());
        Assert.notNull(local, "标签不存在");
        if (!StrUtil.equals(sysTagItem.getValue(), local.getValue())) {
            Assert.isNull(this.selectByTagIdAndValue(sysTagItem.getTagId(), sysTagItem.getValue()),
                    "标签值:{}已存在", sysTagItem.getValue());
        }

        return this.updateById(sysTagItem);
    }

    public SysTagItem selectByTagIdAndValue(String tagId, String value) {
        return this.getOne(new LambdaQueryWrapper<SysTagItem>()
                .eq(SysTagItem::getTagId, tagId)
                .eq(SysTagItem::getValue, value));
    }
}
