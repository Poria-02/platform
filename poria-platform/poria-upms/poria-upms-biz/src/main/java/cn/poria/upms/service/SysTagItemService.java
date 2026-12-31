package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysTagItem;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;

/** 同一标签下的条目值必须唯一。 */
public interface SysTagItemService extends IService<SysTagItem> {

    SysTagItem saveTagItem(SysTagItem sysTagItem);

    boolean updateTagItem(SysTagItem sysTagItem);

    /** 按单个标签键查询条目，标签不存在时抛出业务异常。 */
    List<SysTagItem> selectByKeys(String tagKey);
}
