package cn.poria.common.data.conver;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import cn.poria.common.data.conver.annotation.Tag;
import cn.poria.common.data.conver.annotation.Tags;
import cn.poria.upms.api.entity.SysTagItem;
import cn.poria.upms.api.feign.RemoteTagService;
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

/** 按标签值回填名称、图标或颜色等属性。 */
@Aspect
@Component
public class TagAspect {

    private final ExpressionParser parser = new SpelExpressionParser();

    @Lazy
    @Resource
    private RemoteTagService remoteTagService;

    @AfterReturning(pointcut = "@annotation(tags)", returning = "result")
    public void fillTags(Object result, Tags tags) {
        fill(result, tags.value());
    }

    @AfterReturning(pointcut = "@annotation(tag)", returning = "result")
    public void fillTag(Object result, Tag tag) {
        fill(result, tag);
    }

    private void fill(Object result, Tag... tags) {
        List<?> rows = ConverAspect.rows(result);
        if (rows.isEmpty()) {
            return;
        }

        Map<String, Map<String, SysTagItem>> cache = ConverAspect.requestCache(TagAspect.class);
        for (Tag tag : tags) {
            Map<String, SysTagItem> items = cache.computeIfAbsent(tag.tagKey(), this::loadItems);
            if (items.isEmpty()) {
                continue;
            }
            Expression key = parser.parseExpression(tag.key());
            Expression field = parser.parseExpression(tag.value());
            for (Object row : rows) {
                SysTagItem item = items.get(key.getValue(row, String.class));
                if (item != null) {
                    Object value = BeanUtil.getFieldValue(item, tag.itemKey());
                    field.setValue(row, Convert.toStr(value));
                }
            }
        }
    }

    private Map<String, SysTagItem> loadItems(String tagKey) {
        List<SysTagItem> items = ConverAspect.responseData(remoteTagService.selectItemsByKeys(tagKey));
        if (CollectionUtils.isEmpty(items)) {
            return Map.of();
        }
        Map<String, SysTagItem> values = new HashMap<>();
        for (SysTagItem item : items) {
            values.put(item.getValue(), item);
        }
        return values;
    }
}
