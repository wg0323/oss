package com.osplatform.platform.framework.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Jackson 全局序列化规则验证。
 *
 * @author os-platform
 */
class JsonConfigTest {

    private final ObjectMapper objectMapper = buildMapper();

    private static ObjectMapper buildMapper() {
        Jackson2ObjectMapperBuilder builder = Jackson2ObjectMapperBuilder.json();
        new JsonConfig().jsonCustomizer().customize(builder);
        return builder.build();
    }

    @Test
    void longValuesAreSerializedAsStrings() throws Exception {
        String json = objectMapper.writeValueAsString(new LongPayload());

        assertThat(json).contains("\"id\":\"9007199254740993\"");
        assertThat(json).contains("\"size\":\"1099511627776\"");
        assertThat(json).contains("\"count\":3");
    }

    @Test
    void localDateTimeIsSerializedWithShanghaiOffset() throws Exception {
        String json = objectMapper.writeValueAsString(new TimePayload());

        assertThat(json).isEqualTo("{\"time\":\"2026-11-30T10:15:30+08:00\"}");
    }

    @Test
    void localDateTimeWithOffsetRoundTrips() throws Exception {
        TimePayload payload = objectMapper.readValue(
                "{\"time\":\"2026-11-30T10:15:30+08:00\"}", TimePayload.class);

        assertThat(payload.time).isEqualTo(LocalDateTime.of(2026, 11, 30, 10, 15, 30));
    }

    @Test
    void localDateTimeAcceptsPlainLocalFormat() throws Exception {
        TimePayload payload = objectMapper.readValue("{\"time\":\"2026-11-30T10:15:30\"}", TimePayload.class);

        assertThat(payload.time).isEqualTo(LocalDateTime.of(2026, 11, 30, 10, 15, 30));
    }

    static class LongPayload {

        public Long id = 9007199254740993L;

        public long size = 1099511627776L;

        public int count = 3;
    }

    static class TimePayload {

        public LocalDateTime time = LocalDateTime.of(2026, 11, 30, 10, 15, 30);
    }
}
