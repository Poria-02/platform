package cn.poria.common.data.conver;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.core.util.R;
import cn.poria.common.data.conver.annotation.DefaultValue;
import cn.poria.upms.api.feign.RemoteParamService;
import com.baomidou.mybatisplus.core.metadata.IPage;
import jakarta.annotation.Resource;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.context.annotation.Lazy;
import org.springframework.expression.Expression;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;

import java.util.List;

/** 根据公共参数配置，为返回结果中的空字段填充默认值。 */
@Aspect
@Component
public class DefaultValueAspect {

	private final ExpressionParser parser = new SpelExpressionParser();

	@Lazy
	@Resource
	private RemoteParamService remoteParamService;

	@AfterReturning(pointcut = "@annotation(defaultValue)", returning = "result")
	public void fillDefaultValue(Object result, DefaultValue defaultValue) {
		if (!(result instanceof R<?> response)) {
			return;
		}
		Object data = response.getData() instanceof IPage<?> page ? page.getRecords() : response.getData();
		if (data == null || data instanceof List<?> list && list.isEmpty()) {
			return;
		}

		R<String> parameter = remoteParamService.publicKey(defaultValue.key());
		if (parameter == null || !parameter.isSuccess() || parameter.getData() == null) {
			return;
		}

		Expression field = parser.parseExpression(defaultValue.field());
		List<?> rows = data instanceof List<?> list ? list : List.of(data);
		for (Object row : rows) {
			Object value = field.getValue(row);
			if (value == null || value instanceof String text && StrUtil.isBlank(text)) {
				field.setValue(row, parameter.getData());
			}
		}
	}
}
