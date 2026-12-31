package cn.poria.common.data.conver;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.util.R;
import cn.poria.common.core.util.WebUtils;
import cn.poria.common.data.conver.annotation.ConverData;
import cn.poria.common.data.conver.annotation.ConverDatas;
import cn.poria.common.data.conver.dao.ConverDao;
import cn.poria.common.data.conver.model.ConverReq;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.net.URI;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/** 按结果中的键批量查询本地或远程数据，再回填目标字段。 */
@Aspect
@Component
@Slf4j
public class ConverAspect {

    private static final Pattern NESTED_FIELD = Pattern.compile("[a-zA-Z_$][\\w$]*(?:\\.[a-zA-Z_$][\\w$]*)+");
    private final ExpressionParser parser = new SpelExpressionParser();

    @Resource
    private Environment environment;

    @Autowired(required = false)
    private ConverDao converDao;

    @Lazy
    @Resource
    private RemoteConverService remoteConverService;

    @AfterReturning(pointcut = "@annotation(rules)", returning = "result")
    public void fillFields(Object result, ConverDatas rules) {
        List<?> rows = rows(result);
        for (ConverData rule : rules.value()) {
            fill(rows, rule);
        }
    }

    @AfterReturning(pointcut = "@annotation(rule)", returning = "result")
    public void fillField(Object result, ConverData rule) {
        fill(rows(result), rule);
    }

    private void fill(List<?> rows, ConverData rule) {
        if (rows.isEmpty()) {
            return;
        }

        Expression key = parseField(rule.key());
        Set<String> keys = new HashSet<>();
        for (Object row : rows) {
            String value = key.getValue(row, String.class);
            if (StrUtil.isNotBlank(value)) {
                keys.add(value);
            }
        }
        if (keys.isEmpty()) {
            return;
        }

        String fieldName = StrUtil.isBlank(rule.value()) ? rule.key().replaceFirst("Id$", "Name") : rule.value();
        String dbKey = StrUtil.isBlank(rule.dbKey()) ? columnName(rule.key()) : rule.dbKey();
        String dbValue = StrUtil.isBlank(rule.dbValue()) ? columnName(fieldName) : rule.dbValue();
        ConverReq request = new ConverReq(dbKey, dbValue, rule.table(), keys, rule.condition());
        Map<String, String> values;
        if (StrUtil.isBlank(rule.serviceId())) {
            if (converDao == null) {
                log.error("当前服务未配置本地查询，请检查 Mapper 扫描或指定 serviceId");
                return;
            }
            values = converDao.convertData(request);
        } else {
            URI serviceUri = URI.create(environment.resolveRequiredPlaceholders(rule.serviceId()));
            values = responseData(remoteConverService.convert(serviceUri, request));
        }
        if (CollectionUtils.isEmpty(values)) {
            return;
        }

        Expression field = parseField(fieldName);
        for (Object row : rows) {
            String code = key.getValue(row, String.class);
            String value = StrUtil.isBlank(code) ? null : values.get(code);
            if (StrUtil.isNotBlank(value)) {
                field.setValue(row, value);
            }
        }
    }

    // 只为普通嵌套字段启用空值安全访问，保留其他 SpEL 表达式的原意。
    private Expression parseField(String path) {
        String field = path.replace("?.", ".");
        return parser.parseExpression(NESTED_FIELD.matcher(field).matches() ? field.replace(".", "?.") : path);
    }

    private String columnName(String field) {
        return StrUtil.toSymbolCase(field.substring(field.lastIndexOf('.') + 1), '_');
    }

    /** 失败响应不参与回填，包括原接口和回填使用的远程接口。 */
    static <T> T responseData(R<T> response) {
        return response != null && response.isSuccess() ? response.getData() : null;
    }

    /** 统一提取待回填记录，保留分页和响应对象本身。 */
    static List<?> rows(Object result) {
        if (result instanceof R<?> response) {
            result = responseData(response);
        }
        if (result instanceof IPage<?> page) {
            result = page.getRecords();
        }
        if (result instanceof Collection<?> records) {
            return records.stream().filter(Objects::nonNull).toList();
        }
        return result == null ? List.of() : List.of(result);
    }

    /** 字典和标签按切面分开存放。没有 HTTP 请求时，仅在当前批次内复用。 */
    @SuppressWarnings("unchecked")
    static <T> Map<String, T> requestCache(Class<?> aspect) {
        HttpServletRequest request = WebUtils.getRequest();
        if (request == null) {
            return new HashMap<>();
        }
        String name = aspect.getName();
        Map<String, T> cache = (Map<String, T>) request.getAttribute(name);
        if (cache == null) {
            cache = new HashMap<>();
            request.setAttribute(name, cache);
        }
        return cache;
    }
}
