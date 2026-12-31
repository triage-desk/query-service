package dev.eyad_sharkawy.triage_desk.query_service.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.KafkaEventHeaders;
import dev.eyad_sharkawy.triage_desk.common.events.TicketAssignedEvent;
import dev.eyad_sharkawy.triage_desk.common.events.TicketCreatedEvent;
import dev.eyad_sharkawy.triage_desk.common.events.TicketResolvedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketSearchRepository;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.kafka.core.KafkaTemplate;

class TicketEventProjectionKafkaIT extends AbstractQueryIntegrationTest {

    @Value("${app.query.tickets-topic}")
    private String ticketsTopic;

    @Autowired private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private TicketSearchRepository ticketSearchRepository;
    @Autowired private TicketDocumentRepository ticketDocumentRepository;
    @Autowired private ElasticsearchOperations elasticsearchOperations;

    @BeforeEach
    void setUp() {
        ticketDocumentRepository.deleteAll();
        elasticsearchOperations.indexOps(TicketDocument.class).refresh();
    }

    @Test
    @DisplayName(
            "Should project TicketCreated, TicketAssigned, and TicketResolved Kafka events into"
                    + " Elasticsearch")
    void shouldProjectTicketLifecycleEventsFromKafka() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();
        Instant createdAt = Instant.now().minus(2, ChronoUnit.HOURS);
        Instant slaDueAt = createdAt.plus(4, ChronoUnit.HOURS);

        // 1. TicketCreatedEvent
        TicketCreatedEvent createdEvent =
                new TicketCreatedEvent(
                        ticketId,
                        tenantA,
                        customerId,
                        "customer@acme.test",
                        "Kafka projection test",
                        TicketPriority.URGENT,
                        createdAt,
                        slaDueAt);
        sendEvent(ticketId, tenantA, EventTypes.TICKET_CREATED, createdEvent);

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () -> {
                            TicketDocument doc =
                                    ticketSearchRepository
                                            .findByIdAndTenantId(ticketId, tenantA)
                                            .orElse(null);
                            assertThat(doc).isNotNull();
                            assertThat(doc.getStatus()).isEqualTo(TicketStatus.OPEN);
                            assertThat(doc.getSubject()).isEqualTo("Kafka projection test");
                        });

        // Cross-tenant isolation check
        assertThat(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantB)).isEmpty();

        // 2. TicketAssignedEvent
        Instant assignedAt = createdAt.plus(10, ChronoUnit.MINUTES);
        TicketAssignedEvent assignedEvent =
                new TicketAssignedEvent(ticketId, tenantA, agentId, assignedAt);
        sendEvent(ticketId, tenantA, EventTypes.TICKET_ASSIGNED, assignedEvent);

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () -> {
                            TicketDocument doc =
                                    ticketSearchRepository
                                            .findByIdAndTenantId(ticketId, tenantA)
                                            .orElseThrow();
                            assertThat(doc.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
                            assertThat(doc.getAssignedAgentId()).isEqualTo(agentId);
                        });

        // 3. TicketResolvedEvent
        Instant resolvedAt = createdAt.plus(30, ChronoUnit.MINUTES);
        TicketResolvedEvent resolvedEvent =
                new TicketResolvedEvent(
                        ticketId, tenantA, agentId, "Restarted stuck worker pod", resolvedAt);
        sendEvent(ticketId, tenantA, EventTypes.TICKET_RESOLVED, resolvedEvent);

        await().atMost(Duration.ofSeconds(15))
                .untilAsserted(
                        () -> {
                            TicketDocument doc =
                                    ticketSearchRepository
                                            .findByIdAndTenantId(ticketId, tenantA)
                                            .orElseThrow();
                            assertThat(doc.getStatus()).isEqualTo(TicketStatus.RESOLVED);
                            assertThat(doc.getResolvedBy()).isEqualTo(agentId);
                            assertThat(doc.getResolutionSummary())
                                    .isEqualTo("Restarted stuck worker pod");
                        });
    }

    private void sendEvent(UUID ticketId, UUID tenantId, String eventType, Object payload)
            throws Exception {
        String json = objectMapper.writeValueAsString(payload);
        ProducerRecord<String, String> producerRecord =
                new ProducerRecord<>(ticketsTopic, ticketId.toString(), json);
        producerRecord
                .headers()
                .add(KafkaEventHeaders.EVENT_TYPE, eventType.getBytes(StandardCharsets.UTF_8));
        producerRecord
                .headers()
                .add(
                        KafkaEventHeaders.TENANT_ID,
                        tenantId.toString().getBytes(StandardCharsets.UTF_8));
        kafkaTemplate.send(producerRecord).get();
    }
}
