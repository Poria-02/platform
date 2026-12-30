package cn.poria.upms.service;

import cn.poria.upms.api.entity.SysDictItem;
import com.baomidou.mybatisplus.extension.service.IService;

/** 维护普通字典项，系统内置字典的条目禁止修改和删除。 */
public interface SysDictItemService extends IService<SysDictItem> {

    boolean removeDictItem(String id);

    boolean updateDictItem(SysDictItem item);

    /** 先按字典类型定位字典，再在该字典内按值查询。 */
    SysDictItem findDictItem(String dictCode, String value);
}
