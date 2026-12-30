package cn.poria.upms.service;

import cn.poria.upms.api.constant.DictionaryType;
import cn.poria.upms.api.entity.SysTreeDict;
import cn.poria.upms.api.entity.SysTreeDictItem;
import cn.poria.upms.api.vo.request.treeDict.DictQueryModel;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;

import java.util.List;
import java.util.Optional;

public interface SysTreeDictService extends IService<SysTreeDict> {

    Optional<SysTreeDict> findById(String id);

    /** 按当前用户的数据范围查询字典，供管理端修改和删除前使用。 */
    Optional<SysTreeDict> findUserDictById(String id);

    Optional<SysTreeDict> findByCode(String code);

    IPage<SysTreeDict> page(DictQueryModel queryModel);

    /** 同时删除字典及所属条目，并清除分级字典和城市列表缓存。 */
    boolean removeDictById(String id);

    List<DictionaryType> getAllType();

    SysTreeDictItem saveItem(SysTreeDictItem item);

    /** 按顺序返回指定父节点的直接子项。 */
    List<SysTreeDictItem> findItemsByPid(String dictId, String pid);

    SysTreeDictItem updateItem(SysTreeDictItem item);

    Optional<SysTreeDictItem> findItem(String id);

    /** 按名称前缀筛选字典项，名称为空时返回该字典的所有条目。 */
    List<SysTreeDictItem> findItems(String dictId, String name);
}
