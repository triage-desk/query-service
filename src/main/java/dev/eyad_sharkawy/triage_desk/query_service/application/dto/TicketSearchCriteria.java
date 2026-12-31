package dev.eyad_sharkawy.triage_desk.query_service.application.dto;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@NullMarked
public record TicketSearchCriteria(
        @Nullable String query,
        Set<TicketStatus> statuses,
        Set<TicketPriority> priorities,
        @Nullable UUID assignedAgentId,
        @Nullable Boolean unassignedOnly,
        @Nullable Boolean slaBreached) {
    public TicketSearchCriteria {
        statuses = statuses != null ? Set.copyOf(statuses) : Set.of();
        priorities = priorities != null ? Set.copyOf(priorities) : Set.of();
    }
}
