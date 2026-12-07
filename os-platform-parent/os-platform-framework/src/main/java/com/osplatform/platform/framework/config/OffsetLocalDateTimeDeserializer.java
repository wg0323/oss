package com.osplatform.platform.framework.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

/**
 * 与 OffsetLocalDateTimeSerializer 对称：接受带偏移（如 +08:00）或纯本地 ISO-8601 字符串。
 *
 * <p>幂等重放需要把缓存的响应 JSON 反序列化回来，缺此反序列化器会导致重放 500。</p>
 *
 * @author os-platform
 */
public class OffsetLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {

    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Override
    public LocalDateTime deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        String text = parser.getText();
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(text).atZoneSameInstant(ZONE).toLocalDateTime();
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDateTime.parse(text);
            } catch (DateTimeParseException ex) {
                throw new IOException("无法解析时间: " + text, ex);
            }
        }
    }
}
