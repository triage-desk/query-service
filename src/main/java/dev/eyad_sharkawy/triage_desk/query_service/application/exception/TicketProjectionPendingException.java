package dev.eyad_sharkawy.triage_desk.query_service.application.exception;

import java.util.UUID;
import org.jspecify.annotations.NullMarked;

@NullMarked
public class TicketProjectionPendingException extends RuntimeException {
    public TicketProjectionPendingException(UUID ticketId, String eventType) {
        super(
                "Ticket "
                        + ticketId
                        + " is not yet indexed in Elasticsearch while processing "
                        + eventType);
    }
}
