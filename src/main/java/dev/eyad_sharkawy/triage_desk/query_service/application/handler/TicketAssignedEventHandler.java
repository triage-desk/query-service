package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketAssignedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@NullMarked
@RequiredArgsConstructor
public class TicketAssignedEventHandler implements TicketEventHandler<TicketAssignedEvent> {

    private final TicketDocumentRepository ticketDocumentRepository;

    @Override
    public String eventType() {
        return EventTypes.TICKET_ASSIGNED;
    }

    @Override
    public Class<TicketAssignedEvent> payloadType() {
        return TicketAssignedEvent.class;
    }

    @Override
    public UUID tenantId(TicketAssignedEvent event) {
        return event.tenantId();
    }

    @Override
    public void handle(TicketAssignedEvent event) {
        TicketDocument document =
                TicketProjectionSupport.findDocumentOrThrowProjectionPending(
                        ticketDocumentRepository, event.ticketId(), EventTypes.TICKET_ASSIGNED);

        TicketProjectionSupport.verifyTenantMatch(document, event.tenantId(), event.ticketId());

        document.setAssignedAgentId(event.agentId());
        document.setAssignedAt(event.assignedAt());
        if (document.getStatus() != TicketStatus.RESOLVED
                && document.getStatus() != TicketStatus.CLOSED) {
            document.setStatus(TicketStatus.ASSIGNED);
        }
        document.setUpdatedAt(
                TicketProjectionSupport.latestTimestamp(
                        document.getUpdatedAt(), event.assignedAt()));

        ticketDocumentRepository.save(document);
        log.info(
                "Projected TicketAssigned for ticket {} -> agent {} (tenant {})",
                event.ticketId(),
                event.agentId(),
                event.tenantId());
    }
}
