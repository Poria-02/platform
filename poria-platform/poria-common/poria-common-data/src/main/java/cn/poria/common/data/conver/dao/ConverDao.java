package cn.poria.common.data.conver.dao;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.util.Assert;
import cn.poria.common.data.conver.model.ConverReq;
import cn.poria.common.data.conver.model.ConverResult;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.springframework.util.CollectionUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 本地回填和内部接口共用同一套批量查询规则。 */
@Mapper
public interface ConverDao {

    String IDENTIFIER = "[a-zA-Z_][a-zA-Z0-9_]*";
    Pattern MAX_FIELD = Pattern.compile("(?i)max\\((" + IDENTIFIER + ")\\)");
    Pattern EQUALS_FILTER = Pattern.compile("(" + IDENTIFIER + ")\\s*=\\s*(?:'([^']*)'|(-?\\d+))");

    /** 按键批量查询，重复键保留第一条非空数据。 */
    default Map<String, String> convertData(ConverReq request) {
        if (request == null || CollectionUtils.isEmpty(request.getKeys())) {
            return Map.of();
        }
        List<String> keys = request.getKeys().stream().filter(StrUtil::isNotBlank).toList();
        if (keys.isEmpty()) {
            return Map.of();
        }

        String table = identifier(request.getTable());
        String key = identifier(request.getKeyField());
        String condition = StrUtil.trimToEmpty(request.getCondition());
        QueryWrapper<ConverResult> query = new QueryWrapper<>();

        // 聚合只允许 MAX(字段)，分组列固定为当前查询键。
        String valueColumn;
        Matcher max = MAX_FIELD.matcher(StrUtil.nullToEmpty(request.getValueField()));
        if (max.matches()) {
            valueColumn = "MAX(" + identifier(max.group(1)) + ")";
            query.groupBy(key);
            condition = condition.replaceFirst("(?i)(^|\\s+)group\\s+by\\s+" + request.getKeyField() + "$", "").trim();
        } else {
            valueColumn = identifier(request.getValueField());
        }
        query.select(key + " AS `key`", valueColumn + " AS `value`").in(key, keys);

        // 只提取等值条件的列和值，由 MyBatis 绑定参数。
        if (StrUtil.isNotBlank(condition)) {
            Matcher filter = EQUALS_FILTER.matcher(condition);
            Assert.isTrue(filter.matches(), "字段转换仅支持单个等值条件");
            String value = filter.group(2) == null ? filter.group(3) : filter.group(2);
            query.eq(identifier(filter.group(1)), value);
        }

        List<ConverResult> matches = selectValues(table, query);
        Map<String, String> values = new HashMap<>();
        for (ConverResult match : matches) {
            if (StrUtil.isNotBlank(match.getValue())) {
                values.putIfAbsent(match.getKey(), match.getValue());
            }
        }
        return values;
    }

    private static String identifier(String name) {
        Assert.isTrue(name != null && name.matches(IDENTIFIER), "字段转换表名或字段名不合法");
        return "`" + name + "`";
    }

    /** 表名和投影列已校验，键集合和条件值由 Wrapper 绑定。 */
    @Select("SELECT ${ew.sqlSelect} FROM ${table} ${ew.customSqlSegment}")
    List<ConverResult> selectValues(@Param("table") String table,
            @Param(Constants.WRAPPER) QueryWrapper<ConverResult> query);
}
