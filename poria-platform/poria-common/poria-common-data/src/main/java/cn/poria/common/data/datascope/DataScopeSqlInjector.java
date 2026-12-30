package cn.poria.common.data.datascope;

import com.baomidou.mybatisplus.core.injector.AbstractMethod;
import com.baomidou.mybatisplus.core.injector.DefaultSqlInjector;
import com.baomidou.mybatisplus.core.injector.methods.SelectList;
import com.baomidou.mybatisplus.core.metadata.TableInfo;
import org.apache.ibatis.session.Configuration;

import java.util.List;

/**
 * 在 Mapper 中注册带数据权限的列表、分页和计数查询映射。
 *
 * @date 2020-06-17
 */
public class DataScopeSqlInjector extends DefaultSqlInjector {

    @Override
    public List<AbstractMethod> getMethodList(Configuration configuration, Class<?> mapperClass, TableInfo tableInfo) {
        List<AbstractMethod> methodList = super.getMethodList(configuration, mapperClass, tableInfo);
        // 列表和分页共用查询模板，分页由拦截器在权限过滤之后处理。
        methodList.add(new SelectList("selectListByScope"));
        methodList.add(new SelectList("selectPageByScope"));
        methodList.add(new SelectCountByScope());
        return methodList;
    }
}
