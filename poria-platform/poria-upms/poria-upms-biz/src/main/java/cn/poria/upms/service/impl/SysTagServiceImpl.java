package cn.poria.upms.service.impl;

import cn.poria.common.core.util.Assert;
import cn.poria.upms.api.entity.SysTag;
import cn.poria.upms.mapper.SysTagMapper;
import cn.poria.upms.service.SysTagService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

@Service
public class SysTagServiceImpl extends ServiceImpl<SysTagMapper, SysTag> implements SysTagService {

    @Override
    public SysTag saveTag(SysTag sysTag) {
        Assert.isNull(this.selectByKey(sysTag.getTagKey()), "key:{}已存在", sysTag.getTagKey());
        Assert.isTrue(this.save(sysTag), "标签分类新增失败");
        return sysTag;
    }

    @Override
    public SysTag selectByKey(String key) {
        return this.getOne(new LambdaQueryWrapper<SysTag>().eq(SysTag::getTagKey, key));
    }
}
