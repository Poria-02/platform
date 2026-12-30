package cn.poria.common.security.xss.core;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonStreamContext;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.exc.MismatchedInputException;

import java.io.IOException;

/**
 * jackson xss 处理
 *
 * @author L.cm
 */
public abstract class XssCleanDeserializerBase extends JsonDeserializer<String> {

    @Override
    public String deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
        if (p.hasToken(JsonToken.VALUE_STRING)) {
            // 字符串数组的元素没有字段名，沿用数组所在属性的忽略规则。
            JsonStreamContext context = p.getParsingContext();
            while (context.inArray()) {
                context = context.getParent();
            }
            return clean(context.getCurrentName(), p.getText());
        }
        if (p.currentToken() != null && p.currentToken().isScalarValue()) {
            return p.getValueAsString();
        }
        throw MismatchedInputException.from(p, String.class, "请求参数应为字符串");
    }

    /** 按所属字段的 XSS 规则处理字符串，数组元素沿用数组字段名。 */
    public abstract String clean(String name, String value) throws IOException;
}
