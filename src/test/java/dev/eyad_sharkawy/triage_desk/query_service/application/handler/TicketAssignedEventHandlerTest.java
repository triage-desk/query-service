package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketAssignedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.application.exception.TicketProjectionPendingException;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TicketAssignedEventHandlerTest {

    @Mock private TicketDocumentRepository ticketDocumentRepository;

    @InjectMocks private TicketAssignedEventHandler handler;

    @Test
    void shouldExposeExpectedMetadata() {
        UUID tenantId = UUID.randomUUID();
        TicketAssignedEvent event =
                new TicketAssignedEvent(
                        UUID.randomUUID(), tenantId, UUID.randomUUID(), Instant.now());

        assertThat(handler.eventType()).isEqualTo(EventTypes.TICKET_ASSIGNED);
        assertThat(handler.payloadType()).isEqualTo(TicketAssignedEvent.class);
        assertThat(handler.tenantId(event)).isEqualTo(tenantId);
    }

    @Test
    void shouldAssignOpenTicketAndUpdateTimestamp() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-12-30T10:00:00Z");
        Instant assignedAt = Instant.parse("2026-12-30T10:15:00Z");

        TicketDocument document =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .status(TicketStatus.OPEN)
                        .createdAt(createdAt)
                        .updatedAt(createdAt)
                        .build();

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(document));

        handler.handle(new TicketAssignedEvent(ticketId, tenantId, agentId, assignedAt));

        verify(ticketDocumentRepository).save(document);
        assertThat(document.getAssignedAgentId()).isEqualTo(agentId);
        assertThat(document.getAssignedAt()).isEqualTo(assignedAt);
        assertThat(document.getStatus()).isEqualTo(TicketStatus.ASSIGNED);
        assertThat(document.getUpdatedAt()).isEqualTo(assignedAt);
    }

    @Test
    void shouldPreserveResolvedAndClosedStatusOnLateAssignment() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();
        Instant resolvedAt = Instant.parse("2026-12-30T12:00:00Z");
        Instant lateAssignedAt = Instant.parse("2026-12-30T11:00:00Z");

        TicketDocument resolvedDoc =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .status(TicketStatus.RESOLVED)
                        .updatedAt(resolvedAt)
                        .build();

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(resolvedDoc));
        handler.handle(new TicketAssignedEvent(ticketId, tenantId, agentId, lateAssignedAt));

        assertThat(resolvedDoc.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(resolvedDoc.getUpdatedAt()).isEqualTo(resolvedAt);

        TicketDocument closedDoc =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .status(TicketStatus.CLOSED)
                        .updatedAt(resolvedAt)
                        .build();

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(closedDoc));
        handler.handle(new TicketAssignedEvent(ticketId, tenantId, agentId, lateAssignedAt));

        assertThat(closedDoc.getStatus()).isEqualTo(TicketStatus.CLOSED);
    }

    @Test
    void shouldThrowProjectionPendingWhenTicketNotYetIndexed() {
        UUID ticketId = UUID.randomUUID();
        TicketAssignedEvent event =
                new TicketAssignedEvent(
                        ticketId, UUID.randomUUID(), UUID.randomUUID(), Instant.now());

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> handler.handle(event))
                .isInstanceOf(TicketProjectionPendingException.class)
                .hasMessageContaining(ticketId.toString());

        verify(ticketDocumentRepository, never()).save(any());
    }

    @Test
    void shouldThrowIllegalArgumentOnTenantMismatch() {
        UUID ticketId = UUID.randomUUID();
        TicketDocument document =
                TicketDocument.builder().id(ticketId).tenantId(UUID.randomUUID()).build();

        TicketAssignedEvent event =
                new TicketAssignedEvent(
                        ticketId, UUID.randomUUID(), UUID.randomUUID(), Instant.now());

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(document));

        assertThatThrownBy(() -> handler.handle(event))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Tenant mismatch");

        verify(ticketDocumentRepository, never()).save(any());
    }
}
