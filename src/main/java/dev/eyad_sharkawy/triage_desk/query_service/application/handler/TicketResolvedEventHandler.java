package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketResolvedEvent;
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
public class TicketResolvedEventHandler implements TicketEventHandler<TicketResolvedEvent> {

    private final TicketDocumentRepository ticketDocumentRepository;

    @Override
    public String eventType() {
        return EventTypes.TICKET_RESOLVED;
    }

    @Override
    public Class<TicketResolvedEvent> payloadType() {
        return TicketResolvedEvent.class;
    }

    @Override
    public UUID tenantId(TicketResolvedEvent event) {
        return event.tenantId();
    }

    @Override
    public void handle(TicketResolvedEvent event) {
        TicketDocument document =
                TicketProjectionSupport.findDocumentOrThrowProjectionPending(
                        ticketDocumentRepository, event.ticketId(), EventTypes.TICKET_RESOLVED);

        TicketProjectionSupport.verifyTenantMatch(document, event.tenantId(), event.ticketId());

        document.setResolvedBy(event.resolvedBy());
        document.setResolutionSummary(event.resolutionSummary());
        document.setResolvedAt(event.resolvedAt());
        document.setStatus(TicketStatus.RESOLVED);
        document.setUpdatedAt(
                TicketProjectionSupport.latestTimestamp(
                        document.getUpdatedAt(), event.resolvedAt()));

        ticketDocumentRepository.save(document);
        log.info(
                "Projected TicketResolved for ticket {} by {} (tenant {})",
                event.ticketId(),
                event.resolvedBy(),
                event.tenantId());
    }
}
