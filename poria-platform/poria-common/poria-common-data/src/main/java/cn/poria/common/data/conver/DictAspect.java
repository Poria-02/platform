package cn.poria.common.data.conver;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.data.conver.annotation.Dict;
import cn.poria.common.data.conver.annotation.Dicts;
import cn.poria.upms.api.entity.SysDictItem;
import cn.poria.upms.api.feign.RemoteDictService;
import cn.poria.upms.api.vo.response.treeDict.TreeDictItemVo;
import jakarta.annotation.Resource;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.context.annotation.Lazy;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 查询普通字典或分级字典，按编码回填显示名称。 */
@Aspect
@Component
public class DictAspect {

    private final ExpressionParser parser = new SpelExpressionParser();

    @Lazy
    @Resource
    private RemoteDictService remoteDictService;

    @AfterReturning(pointcut = "@annotation(dicts)", returning = "result")
    public void fillDicts(Object result, Dicts dicts) {
        fill(result, dicts.value());
    }

    @AfterReturning(pointcut = "@annotation(dict)", returning = "result")
    public void fillDict(Object result, Dict dict) {
        fill(result, dict);
    }

    private void fill(Object result, Dict... dicts) {
        List<?> rows = ConverAspect.rows(result);
        if (rows.isEmpty()) {
            return;
        }

        Map<String, Map<String, String>> cache = ConverAspect.requestCache(DictAspect.class);
        for (Dict dict : dicts) {
            String cacheKey = dict.dictType() + ":" + dict.dictCode();
            Map<String, String> labels = cache.computeIfAbsent(cacheKey, key -> loadLabels(dict));
            if (labels.isEmpty()) {
                continue;
            }
            Expression key = parser.parseExpression(dict.key());
            Expression field = parser.parseExpression(dict.value());
            for (Object row : rows) {
                String label = labels.get(key.getValue(row, String.class));
                if (label != null) {
                    field.setValue(row, label);
                }
            }
        }
    }

    private Map<String, String> loadLabels(Dict dict) {
        Map<String, String> labels = new HashMap<>();
        if (dict.dictType() == DictType.ITEM) {
            List<SysDictItem> items = ConverAspect.responseData(
                    remoteDictService.getSysDictItems(dict.dictCode(), SecurityConstants.FROM_IN));
            if (CollectionUtils.isEmpty(items)) {
                return Map.of();
            }
            for (SysDictItem item : items) {
                labels.putIfAbsent(item.getValue(), item.getLabel());
            }
        } else {
            List<TreeDictItemVo> items = ConverAspect.responseData(remoteDictService.dictItems(dict.dictCode()));
            if (CollectionUtils.isEmpty(items)) {
                return Map.of();
            }
            for (TreeDictItemVo item : items) {
                labels.putIfAbsent(item.getValue(), item.getName());
            }
        }
        return labels;
    }
}
