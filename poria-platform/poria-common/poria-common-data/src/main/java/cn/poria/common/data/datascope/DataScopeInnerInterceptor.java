package cn.poria.common.data.datascope;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.ParameterUtils;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.Setter;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.ExpressionVisitorAdapter;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import net.sf.jsqlparser.statement.select.OrderByElement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.select.SelectItem;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;

/**
 * 为携带数据范围参数的 MyBatis 查询应用权限条件，并处理排序和计数。
 *
 * @date 2020/11/29
 */
public class DataScopeInnerInterceptor implements DataScopeInterceptor {

    private static final String SCOPE_ALIAS = "temp_data_scope";

    @Setter
    private DataScopeHandle dataScopeHandle;

    @Override
    public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
            ResultHandler resultHandler, BoundSql boundSql) {
        DataScope scope = findDataScopeObject(boundSql.getParameterObject());
        if (scope == null) {
            return;
        }

        boolean unrestricted = dataScopeHandle.calcScope(scope);
        boolean count = scope.getFunc() == DataScopeFuncEnum.COUNT || ms.getId().endsWith(".selectCountByScope");
        boolean rewrite = !unrestricted || count;
        IPage<?> page = ParameterUtils.findPage(parameter).orElse(null);
        if (!rewrite && (page == null || !page.searchCount() || boundSql.getParameterMappings().isEmpty())) {
            return;
        }

        OrderedSql ordered = moveOrderBy(boundSql.getSql());
        // 带占位符的排序不能直接拼到 COUNT 后面，改用分页插件的子查询计数。
        if (ordered.orderParameters() > 0 && page instanceof Page<?> current && current.searchCount()) {
            current.setOptimizeCountSql(false);
        }
        if (!rewrite) {
            return;
        }

        List<ParameterMapping> original = boundSql.getParameterMappings();
        int orderStart = original.size() - ordered.orderParameters();

        // 权限参数放在原查询和排序参数之间，计数时移除排序及其参数。
        List<ParameterMapping> mappings = new ArrayList<>(original.subList(0, orderStart));
        String condition = scopeCondition(scope, ms, boundSql, mappings);
        if (!count) {
            mappings.addAll(original.subList(orderStart, original.size()));
        }

        PluginUtils.MPBoundSql sql = PluginUtils.mpBoundSql(boundSql);
        sql.parameterMappings(mappings);
        sql.sql(String.format("SELECT %s FROM (%s) %s WHERE %s%s",
                count ? "COUNT(1)" : "*", ordered.sql(), SCOPE_ALIAS, condition, count ? "" : ordered.orderBy()));
    }

    private String scopeCondition(DataScope scope, MappedStatement ms, BoundSql boundSql,
            List<ParameterMapping> mappings) {
        String condition = "1 = 1";
        if (!scope.isAllDepartments()) {
            Set<Long> deptIds = scope.getResolvedDeptIds();
            if (deptIds.isEmpty()) {
                return "1 = 2";
            }

            StringJoiner placeholders = new StringJoiner(", ");
            int index = 0;
            for (Long deptId : deptIds) {
                String key = "__data_scope_dept_" + index++;
                placeholders.add("?");
                mappings.add(new ParameterMapping.Builder(ms.getConfiguration(), key, Long.class).build());
                boundSql.setAdditionalParameter(key, deptId);
            }
            condition = scopeColumn(scope.getScopeDeptName()) + " IN (" + placeholders + ")";
        }

        if (StrUtil.isNotBlank(scope.getUsername())) {
            String key = "__data_scope_username";
            condition += " AND " + scopeColumn(scope.getScopeUserName()) + " = ?";
            mappings.add(new ParameterMapping.Builder(ms.getConfiguration(), key, String.class).build());
            boundSql.setAdditionalParameter(key, scope.getUsername());
        }
        return condition;
    }

    private String scopeColumn(String name) {
        if (name == null || !name.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
            throw new IllegalArgumentException("数据权限字段名称不合法");
        }
        return SCOPE_ALIAS + "." + name;
    }

    /** 排序必须在外层生效，并将原表别名映射到派生表输出列。 */
    private OrderedSql moveOrderBy(String sql) {
        try {
            // 动态 SQL 的连续空行可能被解析成语句结束，导致后续条件丢失。
            if (sql.contains("\n\n")) {
                sql = CCJSqlParserUtil.sanitizeSingleSql(sql);
            }
            Select select = (Select) CCJSqlParserUtil.parse(sql);
            // 即使没有排序，也必须先过滤可见数据，再由分页拦截器限制行数。
            if (select.getLimit() != null || select.getOffset() != null || select.getFetch() != null) {
                throw new IllegalArgumentException("数据权限查询请通过 MyBatis 分页参数设置分页，不能预先限制行数");
            }
            List<OrderByElement> order = select.getOrderByElements();
            if (CollectionUtil.isEmpty(order)) {
                return new OrderedSql(select.toString(), "", 0);
            }

            Map<String, String> names = outputColumns(select);
            int[] parameters = {0};
            ExpressionVisitorAdapter<Void> visitor = new ExpressionVisitorAdapter<>() {
                @Override
                public <S> Void visit(Column field, S context) {
                    String name = names.getOrDefault(field.toString(),
                            names.getOrDefault(field.getColumnName(), field.getColumnName()));
                    field.setTable(new Table(SCOPE_ALIAS));
                    field.setColumnName(name);
                    return null;
                }

                @Override
                public <S> Void visit(JdbcParameter parameter, S context) {
                    parameters[0]++;
                    return null;
                }
            };
            for (OrderByElement element : order) {
                String alias = names.get(element.getExpression().toString());
                if (alias != null) {
                    element.setExpression(new Column(new Table(SCOPE_ALIAS), alias));
                } else {
                    element.getExpression().accept(visitor, null);
                }
            }
            select.setOrderByElements(null);
            return new OrderedSql(select.toString(), Select.orderByToString(order), parameters[0]);
        } catch (JSQLParserException ex) {
            throw new IllegalArgumentException("无法解析数据权限查询 SQL", ex);
        }
    }

    /** 记录原查询字段和输出列的对应关系，例如 u.create_time 映射到 ucreate_time。 */
    private Map<String, String> outputColumns(Select select) {
        Map<String, String> names = new HashMap<>();
        if (!(select instanceof PlainSelect plain)) {
            return names;
        }
        for (SelectItem<?> item : plain.getSelectItems()) {
            String alias = item.getAlias() == null ? null : item.getAlias().getName();
            String expression = item.getExpression().toString();
            if (item.getExpression() instanceof Column source) {
                String output = alias == null ? source.getColumnName() : alias;
                names.put(expression, output);
                names.putIfAbsent(source.getColumnName(), output);
            } else if (alias != null && !expression.contains("?")) {
                // SELECT 和 ORDER BY 中相同的表达式可能绑定不同的值。
                names.put(expression, alias);
            }
        }
        return names;
    }

    /** 分离排序后的 SQL、外层排序子句及其中的参数数量。 */
    private record OrderedSql(String sql, String orderBy, int orderParameters) {
    }

    /** Mapper 可直接传 DataScope，也可以通过 @Param 将它放入参数表。 */
    private DataScope findDataScopeObject(Object parameter) {
        if (parameter instanceof DataScope scope) {
            return scope;
        }
        if (parameter instanceof Map<?, ?> parameters) {
            for (Object value : parameters.values()) {
                if (value instanceof DataScope scope) {
                    return scope;
                }
            }
        }
        return null;
    }
}
