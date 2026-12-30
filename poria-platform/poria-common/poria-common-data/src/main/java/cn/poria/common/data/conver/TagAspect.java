package cn.poria.common.data.conver;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.convert.Convert;
import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.annotation.Tag;
import cn.poria.common.data.conver.annotation.Tags;
import cn.poria.upms.api.entity.SysTagItem;
import cn.poria.upms.api.feign.RemoteTagService;
import com.baomidou.mybatisplus.core.metadata.IPage;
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
		for (Tag tag : tags.value()) {
			fillTag(result, tag);
		}
	}

	@AfterReturning(pointcut = "@annotation(tag)", returning = "result")
	public void fillTag(Object result, Tag tag) {
		if (!(result instanceof R<?> response)) {
			return;
		}
		Object data = response.getData() instanceof IPage<?> page ? page.getRecords() : response.getData();
		if (data == null || data instanceof List<?> list && list.isEmpty()) {
			return;
		}

		R<List<SysTagItem>> items = remoteTagService.selectItemsByKeys(tag.tagKey());
		if (items == null || !items.isSuccess() || CollectionUtils.isEmpty(items.getData())) {
			return;
		}
		Map<String, String> values = new HashMap<>();
		for (SysTagItem item : items.getData()) {
			values.put(item.getValue(), Convert.toStr(BeanUtil.getFieldValue(item, tag.itemKey())));
		}

		Expression key = parser.parseExpression(tag.key());
		Expression field = parser.parseExpression(tag.value());
		List<?> rows = data instanceof List<?> list ? list : List.of(data);
		for (Object row : rows) {
			String code = key.getValue(row, String.class);
			if (values.containsKey(code)) {
				field.setValue(row, values.get(code));
			}
		}
	}
}
