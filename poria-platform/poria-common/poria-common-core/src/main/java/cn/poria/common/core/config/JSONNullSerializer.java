package cn.poria.common.core.config;

import cn.hutool.json.JSONNull;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;

import java.io.IOException;

/**
 * 将 Hutool 的 {@code JSONNull} 写为 JSON 的空值。
 */
public class JSONNullSerializer extends JsonSerializer<JSONNull> {

    @Override
    public void serialize(JSONNull value, JsonGenerator gen, SerializerProvider serializers)
            throws IOException {
        gen.writeNull();
    }
}
