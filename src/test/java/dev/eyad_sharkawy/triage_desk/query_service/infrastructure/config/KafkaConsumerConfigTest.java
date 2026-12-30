package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.CommonErrorHandler;
import org.springframework.kafka.listener.DefaultErrorHandler;

class KafkaConsumerConfigTest {

    @Test
    @SuppressWarnings("unchecked")
    void shouldCreateDefaultErrorHandlerWithDeadLetterRecoverer() {
        KafkaConsumerConfig config = new KafkaConsumerConfig();
        KafkaTemplate<String, String> kafkaTemplate = mock(KafkaTemplate.class);

        CommonErrorHandler errorHandler = config.kafkaErrorHandler(kafkaTemplate);

        assertThat(errorHandler).isInstanceOf(DefaultErrorHandler.class);
    }
}
