package cn.poria.common.data.datascope;

import com.baomidou.mybatisplus.core.injector.methods.SelectList;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.SqlSource;

/**
 * 复用列表查询的筛选条件，由权限拦截器过滤后再计数。
 *
 * @date 2020/6/17
 */
public class SelectCountByScope extends SelectList {

    public SelectCountByScope() {
        super("selectCountByScope");
    }

    @Override
    protected MappedStatement addSelectMappedStatementForTable(Class<?> mapperClass, String id,
            SqlSource sqlSource, TableInfo tableInfo) {
        return addSelectMappedStatementForOther(mapperClass, id, sqlSource, Long.class);
    }
}
