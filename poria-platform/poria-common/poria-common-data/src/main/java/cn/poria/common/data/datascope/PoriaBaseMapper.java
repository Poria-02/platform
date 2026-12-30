package cn.poria.common.data.datascope;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 在 MyBatis-Plus 通用 Mapper 基础上定义带数据范围的列表、分页和计数查询。
 *
 * @date 2020-06-17
 */
public interface PoriaBaseMapper<T> extends BaseMapper<T> {

    /** 按数据权限查询列表，queryWrapper 可为空。 */
    List<T> selectListByScope(@Param(Constants.WRAPPER) Wrapper<T> queryWrapper, @Param("scope") DataScope scope);

    /** 按数据权限查询分页，记录和总数使用相同的可见范围。 */
    <E extends IPage<T>> E selectPageByScope(E page, @Param(Constants.WRAPPER) Wrapper<T> queryWrapper,
            @Param("scope") DataScope scope);

    /** 统计满足查询条件的可见记录数。 */
    Long selectCountByScope(@Param(Constants.WRAPPER) Wrapper<T> queryWrapper, @Param("scope") DataScope scope);
}
