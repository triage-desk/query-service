package dev.eyad_sharkawy.triage_desk.query_service.application.handler;

import dev.eyad_sharkawy.triage_desk.query_service.application.exception.TicketProjectionPendingException;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
final class TicketProjectionSupport {

    private TicketProjectionSupport() {}

    static void verifyTenantMatch(TicketDocument document, UUID eventTenantId, UUID ticketId) {
        if (!eventTenantId.equals(document.getTenantId())) {
            throw new IllegalArgumentException(
                    "Tenant mismatch for ticket "
                            + ticketId
                            + ": event tenant "
                            + eventTenantId
                            + " does not match indexed tenant "
                            + document.getTenantId());
        }
    }

    static Instant latestTimestamp(@Nullable Instant current, Instant candidate) {
        if (current == null || candidate.isAfter(current)) {
            return candidate;
        }
        return current;
    }

    static TicketDocument findDocumentOrThrowProjectionPending(
            TicketDocumentRepository repository, UUID ticketId, String eventType) {
        return repository
                .findById(ticketId)
                .orElseThrow(() -> new TicketProjectionPendingException(ticketId, eventType));
    }
}
