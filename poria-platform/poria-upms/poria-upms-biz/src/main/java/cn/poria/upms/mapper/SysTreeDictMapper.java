package cn.poria.upms.mapper;

import cn.poria.common.data.datascope.DataScope;
import cn.poria.upms.api.entity.SysTreeDict;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface SysTreeDictMapper extends BaseMapper<SysTreeDict> {

    SysTreeDict findById(@Param("id") String id, DataScope dataScope);
}
