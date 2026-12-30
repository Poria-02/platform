package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.entity.SysTreeDict;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface SysTreeDictMapper extends BaseMapper<SysTreeDict> {

    List<SysTreeDict> selectDicts(String code, String name, Integer start, Integer limit, DataScope dataScope);

    Integer selectDictsCount(String code, String name, DataScope dataScope);

    SysTreeDict findById(@Param("id") String id, DataScope dataScope);

    /** 按字典编码物理删除分级字典。 */
    void deleteTreeDict(@Param("list") String deleteList);

    SysTreeDict selectByCode(@Param("code") String code);
}
