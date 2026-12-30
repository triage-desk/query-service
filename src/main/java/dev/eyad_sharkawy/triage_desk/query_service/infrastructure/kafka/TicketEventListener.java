package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.events.KafkaEventHeaders;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketEventHandler;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.Header;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@NullMarked
public class TicketEventListener {

    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final Map<String, TicketEventHandler<?>> handlers;

    public TicketEventListener(
            ObjectMapper objectMapper, Validator validator, List<TicketEventHandler<?>> handlers) {
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.handlers =
                handlers.stream()
                        .collect(
                                Collectors.toUnmodifiableMap(
                                        TicketEventHandler::eventType, Function.identity()));
    }

    @KafkaListener(topics = "${app.query.tickets-topic}", groupId = "${spring.application.name}")
    public void onTicketEvent(ConsumerRecord<String, String> consumerRecord)
            throws JsonProcessingException {
        String eventType = requireEventType(consumerRecord);
        TicketEventHandler<?> handler = handlers.get(eventType);

        if (handler == null) {
            log.debug("Ignoring unsupported ticket event type '{}'", eventType);
            return;
        }

        dispatch(handler, consumerRecord);
    }

    private <T> void dispatch(
            TicketEventHandler<T> handler, ConsumerRecord<String, String> consumerRecord)
            throws JsonProcessingException {
        T event = deserializeAndValidate(consumerRecord, handler.payloadType());
        TenantContext.setTenantId(handler.tenantId(event));
        try {
            handler.handle(event);
        } finally {
            TenantContext.clear();
        }
    }

    private <T> T deserializeAndValidate(
            ConsumerRecord<String, String> consumerRecord, Class<T> type)
            throws JsonProcessingException {
        String payload = consumerRecord.value();
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("Empty payload on ticket topic");
        }
        T event = objectMapper.readValue(payload, type);
        Set<ConstraintViolation<T>> violations = validator.validate(event);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException(violations);
        }
        return event;
    }

    private String requireEventType(ConsumerRecord<String, String> consumerRecord) {
        String eventType = extractHeader(consumerRecord, KafkaEventHeaders.EVENT_TYPE);
        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException("Missing X-Event-Type header on tickets topic");
        }
        return eventType;
    }

    private @Nullable String extractHeader(
            ConsumerRecord<String, String> consumerRecord, String headerName) {
        Header header = consumerRecord.headers().lastHeader(headerName);
        if (header == null || header.value() == null) {
            return null;
        }

        return new String(header.value(), StandardCharsets.UTF_8);
    }
}
