package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.KafkaEventHeaders;
import dev.eyad_sharkawy.triage_desk.common.events.TicketAssignedEvent;
import dev.eyad_sharkawy.triage_desk.common.events.TicketCreatedEvent;
import dev.eyad_sharkawy.triage_desk.common.events.TicketResolvedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketAssignedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketCreatedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.application.handler.TicketResolvedEventHandler;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config.JacksonConfig;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.header.internals.RecordHeader;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TicketEventListenerTest {

    private ObjectMapper objectMapper;
    private ValidatorFactory validatorFactory;
    private TicketDocumentRepository ticketDocumentRepository;
    private TicketCreatedEventHandler createdHandler;
    private TicketAssignedEventHandler assignedHandler;
    private TicketResolvedEventHandler resolvedHandler;
    private TicketEventListener listener;

    @BeforeEach
    void setUp() {
        objectMapper = new JacksonConfig().objectMapper();
        validatorFactory = Validation.buildDefaultValidatorFactory();
        Validator validator = validatorFactory.getValidator();
        ticketDocumentRepository = mock(TicketDocumentRepository.class);
        createdHandler = spy(new TicketCreatedEventHandler(ticketDocumentRepository));
        assignedHandler = spy(new TicketAssignedEventHandler(ticketDocumentRepository));
        resolvedHandler = spy(new TicketResolvedEventHandler(ticketDocumentRepository));
        listener =
                new TicketEventListener(
                        objectMapper,
                        validator,
                        List.of(createdHandler, assignedHandler, resolvedHandler));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        validatorFactory.close();
    }

    @Test
    void shouldRouteTicketCreatedAndManageTenantContext() throws JsonProcessingException {
        UUID tenantId = UUID.randomUUID();
        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        UUID.randomUUID(),
                        tenantId,
                        UUID.randomUUID(),
                        "user@acme.test",
                        "Login issue",
                        TicketPriority.HIGH,
                        Instant.parse("2026-12-30T10:00:00Z"),
                        Instant.parse("2026-12-30T18:00:00Z"));
        ConsumerRecord<String, String> consumerRecord =
                buildRecord(EventTypes.TICKET_CREATED, objectMapper.writeValueAsString(event));

        doAnswer(
                        invocation -> {
                            assertThat(TenantContext.getTenantId()).isEqualTo(tenantId);
                            return null;
                        })
                .when(createdHandler)
                .handle(event);

        listener.onTicketEvent(consumerRecord);

        verify(createdHandler).handle(event);
        assertThat(TenantContext.getTenantId()).isNull();
    }

    @Test
    void shouldRouteTicketAssignedAndTicketResolved() throws JsonProcessingException {
        UUID tenantId = UUID.randomUUID();
        TicketAssignedEvent assignedEvent =
                new TicketAssignedEvent(
                        UUID.randomUUID(),
                        tenantId,
                        UUID.randomUUID(),
                        Instant.parse("2026-12-30T11:00:00Z"));
        doAnswer(inv -> null).when(assignedHandler).handle(assignedEvent);

        listener.onTicketEvent(
                buildRecord(
                        EventTypes.TICKET_ASSIGNED,
                        objectMapper.writeValueAsString(assignedEvent)));
        verify(assignedHandler).handle(assignedEvent);

        TicketResolvedEvent resolvedEvent =
                new TicketResolvedEvent(
                        UUID.randomUUID(),
                        tenantId,
                        UUID.randomUUID(),
                        "Resolved",
                        Instant.parse("2026-12-30T12:00:00Z"));
        doAnswer(inv -> null).when(resolvedHandler).handle(resolvedEvent);

        listener.onTicketEvent(
                buildRecord(
                        EventTypes.TICKET_RESOLVED,
                        objectMapper.writeValueAsString(resolvedEvent)));
        verify(resolvedHandler).handle(resolvedEvent);
        assertThat(TenantContext.getTenantId()).isNull();
    }

    @Test
    void shouldClearTenantContextEvenWhenHandlerThrows() throws JsonProcessingException {
        UUID tenantId = UUID.randomUUID();
        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        UUID.randomUUID(),
                        tenantId,
                        UUID.randomUUID(),
                        "user@acme.test",
                        "Subject",
                        TicketPriority.LOW,
                        Instant.now(),
                        Instant.now());
        ConsumerRecord<String, String> consumerRecord =
                buildRecord(EventTypes.TICKET_CREATED, objectMapper.writeValueAsString(event));

        doThrow(new RuntimeException("ES unavailable")).when(createdHandler).handle(event);

        assertThatThrownBy(() -> listener.onTicketEvent(consumerRecord))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("ES unavailable");

        assertThat(TenantContext.getTenantId()).isNull();
    }

    @Test
    void shouldIgnoreUnsupportedEventType() throws JsonProcessingException {
        ConsumerRecord<String, String> consumerRecord = buildRecord("UnknownEvent", "{}");

        listener.onTicketEvent(consumerRecord);

        verify(createdHandler, never()).handle(any());
        verify(assignedHandler, never()).handle(any());
        verify(resolvedHandler, never()).handle(any());
    }

    @Test
    void shouldThrowIllegalArgumentWhenEventTypeHeaderMissingOrBlank() {
        ConsumerRecord<String, String> missingHeader =
                new ConsumerRecord<>("triage-desk.command.tickets", 0, 0L, "key", "{}");
        assertThatThrownBy(() -> listener.onTicketEvent(missingHeader))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("X-Event-Type");

        ConsumerRecord<String, String> nullHeaderValue =
                new ConsumerRecord<>("triage-desk.command.tickets", 0, 0L, "key", "{}");
        nullHeaderValue.headers().add(new RecordHeader(KafkaEventHeaders.EVENT_TYPE, null));
        assertThatThrownBy(() -> listener.onTicketEvent(nullHeaderValue))
                .isInstanceOf(IllegalArgumentException.class);

        ConsumerRecord<String, String> blankHeader = buildRecord("   ", "{}");
        assertThatThrownBy(() -> listener.onTicketEvent(blankHeader))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldThrowIllegalArgumentWhenPayloadIsNullOrBlank() {
        ConsumerRecord<String, String> nullPayload = buildRecord(EventTypes.TICKET_CREATED, null);
        assertThatThrownBy(() -> listener.onTicketEvent(nullPayload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Empty payload");

        ConsumerRecord<String, String> blankPayload = buildRecord(EventTypes.TICKET_CREATED, "   ");
        assertThatThrownBy(() -> listener.onTicketEvent(blankPayload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Empty payload");
    }

    @Test
    void shouldThrowJsonProcessingExceptionOnMalformedJson() {
        ConsumerRecord<String, String> invalidJson =
                buildRecord(EventTypes.TICKET_CREATED, "{invalid-json");

        assertThatThrownBy(() -> listener.onTicketEvent(invalidJson))
                .isInstanceOf(JsonProcessingException.class);
    }

    @Test
    void shouldThrowConstraintViolationOnInvalidPayloadFields() throws JsonProcessingException {
        TicketCreatedEvent invalidEvent =
                new TicketCreatedEvent(
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        UUID.randomUUID(),
                        "user@acme.test",
                        "   ",
                        TicketPriority.MEDIUM,
                        Instant.now(),
                        Instant.now());
        ConsumerRecord<String, String> consumerRecord =
                buildRecord(
                        EventTypes.TICKET_CREATED, objectMapper.writeValueAsString(invalidEvent));

        assertThatThrownBy(() -> listener.onTicketEvent(consumerRecord))
                .isInstanceOf(ConstraintViolationException.class);
    }

    private ConsumerRecord<String, String> buildRecord(String eventType, String payload) {
        ConsumerRecord<String, String> consumerRecord =
                new ConsumerRecord<>("triage-desk.command.tickets", 0, 0L, "key", payload);
        consumerRecord
                .headers()
                .add(
                        new RecordHeader(
                                KafkaEventHeaders.EVENT_TYPE,
                                eventType.getBytes(StandardCharsets.UTF_8)));
        return consumerRecord;
    }
}
