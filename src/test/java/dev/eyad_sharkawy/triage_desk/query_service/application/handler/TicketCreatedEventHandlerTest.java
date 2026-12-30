package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketCreatedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TicketCreatedEventHandlerTest {

    @Mock private TicketDocumentRepository ticketDocumentRepository;

    @InjectMocks private TicketCreatedEventHandler handler;

    @Test
    void shouldExposeExpectedMetadata() {
        UUID tenantId = UUID.randomUUID();
        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        UUID.randomUUID(),
                        tenantId,
                        UUID.randomUUID(),
                        "customer@acme.test",
                        "Subject",
                        TicketPriority.HIGH,
                        Instant.parse("2026-12-30T10:00:00Z"),
                        Instant.parse("2026-12-30T18:00:00Z"));

        assertThat(handler.eventType()).isEqualTo(EventTypes.TICKET_CREATED);
        assertThat(handler.payloadType()).isEqualTo(TicketCreatedEvent.class);
        assertThat(handler.tenantId(event)).isEqualTo(tenantId);
    }

    @Test
    void shouldCreateNewDocumentWhenTicketDoesNotExist() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-30T10:00:00Z");
        Instant slaDueAt = Instant.parse("2026-12-30T18:00:00Z");
        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        ticketId,
                        tenantId,
                        customerId,
                        "customer@acme.test",
                        "Billing discrepancy",
                        TicketPriority.URGENT,
                        createdAt,
                        slaDueAt);

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.empty());

        handler.handle(event);

        ArgumentCaptor<TicketDocument> captor = ArgumentCaptor.forClass(TicketDocument.class);
        verify(ticketDocumentRepository).save(captor.capture());

        TicketDocument saved = captor.getValue();
        assertThat(saved.getId()).isEqualTo(ticketId);
        assertThat(saved.getTenantId()).isEqualTo(tenantId);
        assertThat(saved.getCustomerId()).isEqualTo(customerId);
        assertThat(saved.getCustomerEmail()).isEqualTo("customer@acme.test");
        assertThat(saved.getSubject()).isEqualTo("Billing discrepancy");
        assertThat(saved.getPriority()).isEqualTo(TicketPriority.URGENT);
        assertThat(saved.getStatus()).isEqualTo(TicketStatus.OPEN);
        assertThat(saved.getCreatedAt()).isEqualTo(createdAt);
        assertThat(saved.getSlaDueAt()).isEqualTo(slaDueAt);
        assertThat(saved.getUpdatedAt()).isEqualTo(createdAt);
    }

    @Test
    void shouldPreserveExistingAssignmentAndNewerUpdatedAtOnReplay() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-30T10:00:00Z");
        Instant newerAssignedAt = Instant.parse("2026-12-30T11:00:00Z");
        Instant slaDueAt = Instant.parse("2026-12-30T18:00:00Z");

        TicketDocument existing =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .customerId(UUID.randomUUID())
                        .customerEmail("old@acme.test")
                        .subject("Old subject")
                        .priority(TicketPriority.LOW)
                        .status(TicketStatus.ASSIGNED)
                        .assignedAgentId(agentId)
                        .assignedAt(newerAssignedAt)
                        .createdAt(createdAt)
                        .slaDueAt(slaDueAt)
                        .updatedAt(newerAssignedAt)
                        .build();

        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        ticketId,
                        tenantId,
                        UUID.randomUUID(),
                        "customer@acme.test",
                        "Updated subject",
                        TicketPriority.HIGH,
                        createdAt,
                        slaDueAt);

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(existing));

        handler.handle(event);

        verify(ticketDocumentRepository).save(existing);
        assertThat(existing.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(existing.getAssignedAgentId()).isEqualTo(agentId);
        assertThat(existing.getSubject()).isEqualTo("Updated subject");
        assertThat(existing.getPriority()).isEqualTo(TicketPriority.HIGH);
        assertThat(existing.getUpdatedAt()).isEqualTo(newerAssignedAt);
    }

    @Test
    void shouldUseEventCreatedAtWhenExistingUpdatedAtIsNull() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-30T10:00:00Z");
        Instant slaDueAt = Instant.parse("2026-12-30T18:00:00Z");

        TicketDocument existing =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .status(TicketStatus.OPEN)
                        .updatedAt(null)
                        .build();

        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        ticketId,
                        tenantId,
                        UUID.randomUUID(),
                        "customer@acme.test",
                        "Subject",
                        TicketPriority.MEDIUM,
                        createdAt,
                        slaDueAt);

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(existing));

        handler.handle(event);

        verify(ticketDocumentRepository).save(existing);
        assertThat(existing.getUpdatedAt()).isEqualTo(createdAt);
    }

    @Test
    void shouldThrowIllegalArgumentExceptionOnTenantMismatch() {
        UUID ticketId = UUID.randomUUID();
        UUID indexedTenantId = UUID.randomUUID();
        UUID eventTenantId = UUID.randomUUID();

        TicketDocument existing =
                TicketDocument.builder().id(ticketId).tenantId(indexedTenantId).build();

        TicketCreatedEvent event =
                new TicketCreatedEvent(
                        ticketId,
                        eventTenantId,
                        UUID.randomUUID(),
                        "customer@acme.test",
                        "Subject",
                        TicketPriority.NONE,
                        Instant.now(),
                        Instant.now());

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> handler.handle(event))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Tenant mismatch");

        verify(ticketDocumentRepository, never()).save(any());
    }
}
