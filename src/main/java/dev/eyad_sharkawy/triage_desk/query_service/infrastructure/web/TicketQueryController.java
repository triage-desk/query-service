package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.web;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.PagedTicketResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketViewResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.service.TicketQueryService;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@NullMarked
@RequiredArgsConstructor
@RequestMapping("/api/v1/{tenantSlug}/tickets")
public class TicketQueryController {

    private final TicketQueryService ticketQueryService;

    @GetMapping
    public ResponseEntity<PagedTicketResponse> searchTickets(
            @RequestParam(required = false) @Nullable String q,
            @RequestParam(required = false) @Nullable Set<TicketStatus> status,
            @RequestParam(required = false) @Nullable Set<TicketPriority> priority,
            @RequestParam(required = false) @Nullable UUID assignedAgentId,
            @RequestParam(required = false) @Nullable Boolean unassignedOnly,
            @RequestParam(required = false) @Nullable Boolean slaBreached,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) @Nullable String sortBy,
            @RequestParam(required = false) @Nullable String sortDir) {

        TicketSearchCriteria criteria =
                new TicketSearchCriteria(
                        q,
                        status != null ? status : Set.of(),
                        priority != null ? priority : Set.of(),
                        assignedAgentId,
                        unassignedOnly,
                        slaBreached);

        return ResponseEntity.ok(
                ticketQueryService.searchTickets(criteria, page, size, sortBy, sortDir));
    }

    @GetMapping("/summary")
    public ResponseEntity<TicketQueueSummaryResponse> getQueueSummary() {
        return ResponseEntity.ok(ticketQueryService.getQueueSummary());
    }

    @GetMapping("/{ticketId}")
    public ResponseEntity<TicketViewResponse> getTicketById(@PathVariable UUID ticketId) {
        return ResponseEntity.ok(ticketQueryService.getTicketById(ticketId));
    }
}
