package dev.eyad_sharkawy.triage_desk.query_service.application.dto;

import java.util.Map;
import org.jspecify.annotations.NullMarked;

@NullMarked
public record TicketQueueSummaryResponse(
        long totalTickets,
        Map<String, Long> byStatus,
        Map<String, Long> byPriority,
        long slaBreachCount) {
    public TicketQueueSummaryResponse {
        byStatus = byStatus != null ? Map.copyOf(byStatus) : Map.of();
        byPriority = byPriority != null ? Map.copyOf(byPriority) : Map.of();
    }
}
