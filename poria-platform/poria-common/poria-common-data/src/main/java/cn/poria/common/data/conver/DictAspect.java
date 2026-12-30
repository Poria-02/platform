package cn.poria.common.data.conver;

import cn.poria.common.core.constant.SecurityConstants;
import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.annotation.Dict;
import cn.poria.common.data.conver.annotation.Dicts;
import cn.poria.upms.api.entity.SysDictItem;
import cn.poria.upms.api.feign.RemoteDictService;
import cn.poria.upms.api.vo.response.treeDict.TreeDictItemVo;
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
		for (Dict dict : dicts.value()) {
			fillDict(result, dict);
		}
	}

	@AfterReturning(pointcut = "@annotation(dict)", returning = "result")
	public void fillDict(Object result, Dict dict) {
		Object data = result instanceof R<?> response ? response.getData() : result;
		if (data instanceof IPage<?> page) {
			data = page.getRecords();
		}
		if (data == null || data instanceof List<?> list && list.isEmpty()) {
			return;
		}

		Map<String, String> labels = new HashMap<>();
		if (dict.dictType() == DictType.ITEM) {
			R<List<SysDictItem>> items = remoteDictService.getSysDictItems(dict.dictCode(), SecurityConstants.FROM_IN);
			if (items == null || !items.isSuccess() || CollectionUtils.isEmpty(items.getData())) {
				return;
			}
			for (SysDictItem item : items.getData()) {
				labels.putIfAbsent(item.getValue(), item.getLabel());
			}
		} else {
			R<List<TreeDictItemVo>> items = remoteDictService.dictItems(dict.dictCode());
			if (items == null || !items.isSuccess() || CollectionUtils.isEmpty(items.getData())) {
				return;
			}
			for (TreeDictItemVo item : items.getData()) {
				labels.putIfAbsent(item.getValue(), item.getName());
			}
		}

		Expression key = parser.parseExpression(dict.key());
		Expression field = parser.parseExpression(dict.value());
		List<?> rows = data instanceof List<?> list ? list : List.of(data);
		for (Object row : rows) {
			String label = labels.get(key.getValue(row, String.class));
			if (label != null) {
				field.setValue(row, label);
			}
		}
	}
}
