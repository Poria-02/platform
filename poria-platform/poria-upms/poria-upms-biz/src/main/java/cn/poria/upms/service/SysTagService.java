package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysTag;
import com.baomidou.mybatisplus.extension.service.IService;

public interface SysTagService extends IService<SysTag> {

    /** 按标签键检查唯一性，重复时拒绝新增。 */
    SysTag saveTag(SysTag sysTag);

    SysTag selectByKey(String key);
}
