package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.events.EventTypes;
import dev.eyad_sharkawy.triage_desk.common.events.TicketCreatedEvent;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@NullMarked
@RequiredArgsConstructor
public class TicketCreatedEventHandler implements TicketEventHandler<TicketCreatedEvent> {

    private final TicketDocumentRepository ticketDocumentRepository;

    @Override
    public String eventType() {
        return EventTypes.TICKET_CREATED;
    }

    @Override
    public Class<TicketCreatedEvent> payloadType() {
        return TicketCreatedEvent.class;
    }

    @Override
    public UUID tenantId(TicketCreatedEvent event) {
        return event.tenantId();
    }

    @Override
    public void handle(TicketCreatedEvent event) {
        TicketPriority priority = event.priority();
        Optional<TicketDocument> existingOpt = ticketDocumentRepository.findById(event.ticketId());

        TicketDocument document;
        if (existingOpt.isPresent()) {
            document = existingOpt.get();
            TicketProjectionSupport.verifyTenantMatch(document, event.tenantId(), event.ticketId());
            document.setCustomerId(event.customerId());
            document.setCustomerEmail(event.customerEmail());
            document.setSubject(event.subject());
            document.setPriority(priority);
            document.setCreatedAt(event.createdAt());
            document.setSlaDueAt(event.slaDueAt());
            document.setUpdatedAt(
                    TicketProjectionSupport.latestTimestamp(
                            document.getUpdatedAt(), event.createdAt()));
        } else {
            document =
                    TicketDocument.builder()
                            .id(event.ticketId())
                            .tenantId(event.tenantId())
                            .customerId(event.customerId())
                            .customerEmail(event.customerEmail())
                            .subject(event.subject())
                            .priority(priority)
                            .status(TicketStatus.OPEN)
                            .createdAt(event.createdAt())
                            .slaDueAt(event.slaDueAt())
                            .updatedAt(event.createdAt())
                            .build();
        }

        ticketDocumentRepository.save(document);
        log.info(
                "Projected TicketCreated for ticket {} (tenant {})",
                event.ticketId(),
                event.tenantId());
    }
}
