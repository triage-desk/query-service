package dev.eyad_sharkawy.triage_desk.query_service.application.dto;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.domain.enums.SlaStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

@Builder
@NullMarked
public record TicketViewResponse(
        UUID id,
        UUID tenantId,
        UUID customerId,
        String customerEmail,
        String subject,
        TicketPriority priority,
        TicketStatus status,
        @Nullable UUID assignedAgentId,
        @Nullable UUID resolvedBy,
        @Nullable String resolutionSummary,
        Instant createdAt,
        Instant slaDueAt,
        @Nullable Instant assignedAt,
        @Nullable Instant resolvedAt,
        Instant updatedAt,
        long slaRemainingSeconds,
        boolean slaBreached,
        SlaStatus slaStatus) {}
