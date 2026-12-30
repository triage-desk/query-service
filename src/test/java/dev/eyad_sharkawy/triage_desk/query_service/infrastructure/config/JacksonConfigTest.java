package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class JacksonConfigTest {

    private final ObjectMapper objectMapper = new JacksonConfig().objectMapper();

    @Test
    void shouldSerializeInstantsAsIsoStringsAndEnableUnknownEnumFallback()
            throws JsonProcessingException {
        Instant timestamp = Instant.parse("2026-12-30T10:15:30Z");

        String json = objectMapper.writeValueAsString(timestamp);

        assertThat(json).isEqualTo("\"2026-12-30T10:15:30Z\"");
        assertThat(objectMapper.isEnabled(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS))
                .isFalse();
        assertThat(
                        objectMapper.isEnabled(
                                DeserializationFeature
                                        .READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE))
                .isTrue();
    }
}
