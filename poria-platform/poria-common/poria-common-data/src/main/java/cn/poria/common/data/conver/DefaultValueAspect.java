package cn.poria.common.data.conver;

import cn.hutool.core.util.StrUtil;
import cn.poria.common.data.conver.annotation.DefaultValue;
import cn.poria.upms.api.feign.RemoteParamService;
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
        List<?> rows = ConverAspect.rows(result);
        if (rows.isEmpty()) {
            return;
        }

        Expression field = parser.parseExpression(defaultValue.field());
        String fallback = null;
        for (Object row : rows) {
            Object value = field.getValue(row);
            boolean empty = value == null || value instanceof String text && StrUtil.isBlank(text);
            if (!empty) {
                continue;
            }

            // 仅在遇到第一个空字段时读取公共参数。
            if (fallback == null) {
                fallback = ConverAspect.responseData(remoteParamService.publicKey(defaultValue.key()));
                if (fallback == null) {
                    return;
                }
            }
            field.setValue(row, fallback);
        }
    }
}
