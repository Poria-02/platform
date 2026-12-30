package cn.poria.common.data.conver;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.annotation.ConverData;
import cn.poria.common.data.conver.annotation.ConverDatas;
import cn.poria.common.data.conver.dao.ConverDao;
import cn.poria.common.data.conver.model.ConverReq;
import cn.poria.common.data.conver.model.ConverResult;
import cn.poria.common.data.util.EncryptTypeUtil;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 每条转换规则按结果中的键批量查询一次，再将对应的值回填到目标字段。 */
@Aspect
@Component
@Slf4j
public class ConverAspect {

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
		for (ConverData rule : rules.value()) {
			fillField(result, rule);
		}
	}

	@AfterReturning(pointcut = "@annotation(rule)", returning = "result")
	public void fillField(Object result, ConverData rule) {
		Object data = result instanceof R<?> response ? response.getData() : result;
		if (data instanceof IPage<?> page) {
			data = page.getRecords();
		}
		if (data == null) {
			return;
		}

		List<?> rows = data instanceof List<?> list ? list : List.of(data);
		Expression key = parser.parseExpression(rule.key());
		Set<String> keys = new HashSet<>();
		for (Object row : rows) {
			String value = key.getValue(row, String.class);
			if (value != null) {
				keys.add(value);
			}
		}
		if (keys.isEmpty()) {
			return;
		}

		String fieldName = StrUtil.blankToDefault(rule.value(), rule.key().replace("Id", "Name"));
		String dbKey = StrUtil.isBlank(rule.dbKey()) ? columnName(rule.key()) : rule.dbKey();
		String dbValue = StrUtil.isBlank(rule.dbValue()) ? columnName(fieldName) : rule.dbValue();
		Map<String, String> values;
		if (StrUtil.isBlank(rule.serviceId())) {
			if (converDao == null) {
				log.error("数据转换不支持本地查询，请配置 MapperScan");
				return;
			}
			List<ConverResult> matches = converDao.convertData(keys, rule.table(), dbKey, dbValue, rule.condition());
			if (CollectionUtils.isEmpty(matches)) {
				return;
			}
			values = new HashMap<>();
			for (ConverResult match : matches) {
				values.putIfAbsent(match.getKey(), match.getValue());
			}
		} else {
			URI serviceUri = URI.create(environment.resolveRequiredPlaceholders(rule.serviceId()));
			ConverReq request = new ConverReq(dbKey, dbValue, rule.table(), keys, rule.condition());
			R<Map<String, String>> response = remoteConverService.convert(serviceUri, request);
			if (response == null || !response.isSuccess() || CollectionUtils.isEmpty(response.getData())) {
				return;
			}
			values = response.getData();
		}

		Expression field = parser.parseExpression(fieldName);
		boolean decrypt = "cus_user_patient".equals(rule.table()) && "idcard".equals(rule.dbValue());
		for (Object row : rows) {
			String value = values.get(key.getValue(row, String.class));
			if (value != null) {
				field.setValue(row, decrypt ? EncryptTypeUtil.getResultDecrypt(value) : value);
			}
		}
	}

	private String columnName(String field) {
		return StrUtil.toSymbolCase(field.substring(field.lastIndexOf('.') + 1), '_');
	}
}
