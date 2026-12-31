package dev.eyad_sharkawy.triage_desk.query_service.application.service;

import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.exceptions.ResourceNotFoundException;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.PagedTicketResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketViewResponse;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.domain.enums.SlaStatus;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config.QueryProperties;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketSearchRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Service;

@Service
@NullMarked
@RequiredArgsConstructor
public class TicketQueryService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final String DEFAULT_SORT_BY = TicketDocument.Fields.createdAt;
    private static final Map<String, String> ALLOWED_SORT_FIELDS =
            Map.of(
                    "createdAt", TicketDocument.Fields.createdAt,
                    "slaDueAt", TicketDocument.Fields.slaDueAt,
                    "updatedAt", TicketDocument.Fields.updatedAt,
                    "subject", TicketDocument.Fields.subject + ".keyword");

    private final TicketSearchRepository ticketSearchRepository;
    private final QueryProperties queryProperties;
    private final Clock clock;

    public PagedTicketResponse searchTickets(
            TicketSearchCriteria criteria,
            int page,
            int size,
            @Nullable String sortBy,
            @Nullable String sortDir) {
        UUID tenantId = TenantContext.requireTenantId();
        Instant now = Instant.now(clock);

        int safePage = Math.max(0, page);
        int safeSize = Math.clamp(size, 1, MAX_PAGE_SIZE);
        Sort sort = buildSort(sortBy, sortDir);
        Pageable pageable = PageRequest.of(safePage, safeSize, sort);

        SearchHits<TicketDocument> hits =
                ticketSearchRepository.search(tenantId, criteria, pageable, now);

        List<TicketViewResponse> items =
                hits.stream()
                        .map(SearchHit::getContent)
                        .map(document -> toViewResponse(document, now))
                        .toList();

        long totalElements = hits.getTotalHits();
        int totalPages =
                totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);

        return new PagedTicketResponse(items, safePage, safeSize, totalElements, totalPages);
    }

    public TicketViewResponse getTicketById(UUID ticketId) {
        UUID tenantId = TenantContext.requireTenantId();
        Instant now = Instant.now(clock);

        TicketDocument document =
                ticketSearchRepository
                        .findByIdAndTenantId(ticketId, tenantId)
                        .orElseThrow(
                                () ->
                                        new ResourceNotFoundException(
                                                "Ticket not found: " + ticketId));

        return toViewResponse(document, now);
    }

    public TicketQueueSummaryResponse getQueueSummary() {
        UUID tenantId = TenantContext.requireTenantId();
        return ticketSearchRepository.aggregateSummary(tenantId, Instant.now(clock));
    }

    private Sort buildSort(@Nullable String sortBy, @Nullable String sortDir) {
        String key = (sortBy == null || sortBy.isBlank()) ? DEFAULT_SORT_BY : sortBy.trim();
        String esField = ALLOWED_SORT_FIELDS.get(key);
        if (esField == null) {
            throw new IllegalArgumentException(
                    "Unsupported sortBy field '"
                            + key
                            + "'. Allowed: "
                            + ALLOWED_SORT_FIELDS.keySet());
        }

        Sort.Direction direction =
                (sortDir != null && "asc".equals(sortDir.trim().toLowerCase(Locale.ROOT)))
                        ? Sort.Direction.ASC
                        : Sort.Direction.DESC;

        return Sort.by(direction, esField);
    }

    private TicketViewResponse toViewResponse(TicketDocument document, Instant now) {
        boolean terminal =
                document.getStatus() == TicketStatus.RESOLVED
                        || document.getStatus() == TicketStatus.CLOSED;

        Instant referenceTime =
                (terminal && document.getResolvedAt() != null) ? document.getResolvedAt() : now;
        long remainingSeconds =
                Duration.between(referenceTime, document.getSlaDueAt()).getSeconds();
        boolean breached = referenceTime.isAfter(document.getSlaDueAt());

        SlaStatus slaStatus;
        if (terminal) {
            slaStatus = breached ? SlaStatus.BREACHED : SlaStatus.MET;
        } else if (breached) {
            slaStatus = SlaStatus.BREACHED;
        } else if (remainingSeconds <= queryProperties.slaAtRiskThresholdMinutes() * 60L) {
            slaStatus = SlaStatus.AT_RISK;
        } else {
            slaStatus = SlaStatus.ON_TRACK;
        }

        return TicketViewResponse.builder()
                .id(document.getId())
                .tenantId(document.getTenantId())
                .customerId(document.getCustomerId())
                .customerEmail(document.getCustomerEmail())
                .subject(document.getSubject())
                .priority(document.getPriority())
                .status(document.getStatus())
                .assignedAgentId(document.getAssignedAgentId())
                .resolvedBy(document.getResolvedBy())
                .resolutionSummary(document.getResolutionSummary())
                .createdAt(document.getCreatedAt())
                .slaDueAt(document.getSlaDueAt())
                .assignedAt(document.getAssignedAt())
                .resolvedAt(document.getResolvedAt())
                .updatedAt(document.getUpdatedAt())
                .slaRemainingSeconds(remainingSeconds)
                .slaBreached(breached)
                .slaStatus(slaStatus)
                .build();
    }
}
