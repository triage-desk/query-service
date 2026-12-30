package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketResolvedEvent;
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
class TicketResolvedEventHandlerTest {

    @Mock private TicketDocumentRepository ticketDocumentRepository;

    @InjectMocks private TicketResolvedEventHandler handler;

    @Test
    void shouldExposeExpectedMetadata() {
        UUID tenantId = UUID.randomUUID();
        TicketResolvedEvent event =
                new TicketResolvedEvent(
                        UUID.randomUUID(), tenantId, UUID.randomUUID(), "Fixed", Instant.now());

        assertThat(handler.eventType()).isEqualTo(EventTypes.TICKET_RESOLVED);
        assertThat(handler.payloadType()).isEqualTo(TicketResolvedEvent.class);
        assertThat(handler.tenantId(event)).isEqualTo(tenantId);
    }

    @Test
    void shouldResolveTicketAndUpdateFields() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID resolvedBy = UUID.randomUUID();
        Instant assignedAt = Instant.parse("2026-12-30T10:15:00Z");
        Instant resolvedAt = Instant.parse("2026-12-30T12:00:00Z");

        TicketDocument document =
                TicketDocument.builder()
                        .id(ticketId)
                        .tenantId(tenantId)
                        .status(TicketStatus.ASSIGNED)
                        .updatedAt(assignedAt)
                        .build();

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(document));

        handler.handle(
                new TicketResolvedEvent(
                        ticketId, tenantId, resolvedBy, "Issued full refund", resolvedAt));

        verify(ticketDocumentRepository).save(document);
        assertThat(document.getResolvedBy()).isEqualTo(resolvedBy);
        assertThat(document.getResolutionSummary()).isEqualTo("Issued full refund");
        assertThat(document.getResolvedAt()).isEqualTo(resolvedAt);
        assertThat(document.getStatus()).isEqualTo(TicketStatus.RESOLVED);
        assertThat(document.getUpdatedAt()).isEqualTo(resolvedAt);
    }

    @Test
    void shouldThrowProjectionPendingWhenTicketNotYetIndexed() {
        UUID ticketId = UUID.randomUUID();
        TicketResolvedEvent event =
                new TicketResolvedEvent(
                        ticketId, UUID.randomUUID(), UUID.randomUUID(), "Done", Instant.now());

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

        TicketResolvedEvent event =
                new TicketResolvedEvent(
                        ticketId, UUID.randomUUID(), UUID.randomUUID(), "Done", Instant.now());

        when(ticketDocumentRepository.findById(ticketId)).thenReturn(Optional.of(document));

        assertThatThrownBy(() -> handler.handle(event))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Tenant mismatch");

        verify(ticketDocumentRepository, never()).save(any());
    }
}
