package dev.eyad_sharkawy.triage_desk.query_service.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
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
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;

class TicketQueryServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private TicketSearchRepository ticketSearchRepository;
    private TicketQueryService service;
    private UUID tenantId;

    @BeforeEach
    void setUp() {
        ticketSearchRepository = mock(TicketSearchRepository.class);
        QueryProperties properties = new QueryProperties("", "", 60L);
        service = new TicketQueryService(ticketSearchRepository, properties, FIXED_CLOCK);
        tenantId = UUID.randomUUID();
        TenantContext.setTenantId(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchTicketsShouldClampPaginationAndApplyDefaultAndCustomSort() {
        TicketSearchCriteria criteria =
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null);
        TicketDocument doc = buildDocument(TicketStatus.OPEN, NOW.plusSeconds(7200), null);

        SearchHit<TicketDocument> hit = mock(SearchHit.class);
        when(hit.getContent()).thenReturn(doc);
        SearchHits<TicketDocument> hits = mock(SearchHits.class);
        when(hits.stream()).thenReturn(Stream.of(hit));
        when(hits.getTotalHits()).thenReturn(25L);
        when(ticketSearchRepository.search(
                        eq(tenantId), eq(criteria), any(Pageable.class), eq(NOW)))
                .thenReturn(hits);

        PagedTicketResponse defaultResp = service.searchTickets(criteria, -2, 250, null, null);

        assertThat(defaultResp.page()).isZero();
        assertThat(defaultResp.size()).isEqualTo(100);
        assertThat(defaultResp.totalElements()).isEqualTo(25L);
        assertThat(defaultResp.totalPages()).isEqualTo(1);
        assertThat(defaultResp.items()).hasSize(1);
        assertThat(defaultResp.items().getFirst().slaStatus()).isEqualTo(SlaStatus.ON_TRACK);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketSearchRepository)
                .search(eq(tenantId), eq(criteria), pageableCaptor.capture(), eq(NOW));
        Sort.Order defaultOrder = pageableCaptor.getValue().getSort().getOrderFor("createdAt");
        assertThat(defaultOrder).isNotNull();
        assertThat(defaultOrder.getDirection()).isEqualTo(Sort.Direction.DESC);

        SearchHits<TicketDocument> emptyHits = mock(SearchHits.class);
        when(emptyHits.stream()).thenReturn(Stream.empty());
        when(emptyHits.getTotalHits()).thenReturn(0L);
        when(ticketSearchRepository.search(
                        eq(tenantId), eq(criteria), any(Pageable.class), eq(NOW)))
                .thenReturn(emptyHits);

        PagedTicketResponse customResp = service.searchTickets(criteria, 1, 0, "subject", "ASC");
        assertThat(customResp.page()).isEqualTo(1);
        assertThat(customResp.size()).isEqualTo(1);
        assertThat(customResp.totalPages()).isZero();

        ArgumentCaptor<Pageable> customCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(ticketSearchRepository, times(2))
                .search(eq(tenantId), eq(criteria), customCaptor.capture(), eq(NOW));
        Sort.Order subjectOrder = customCaptor.getValue().getSort().getOrderFor("subject.keyword");
        assertThat(subjectOrder).isNotNull();
        assertThat(subjectOrder.getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void searchTicketsShouldRejectUnsupportedSortField() {
        TicketSearchCriteria criteria =
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null);

        assertThatThrownBy(() -> service.searchTickets(criteria, 0, 20, "invalidField", "desc"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported sortBy field");
    }

    @Test
    void getTicketByIdShouldComputeAllSlaStatesCorrectly() {
        UUID ticketId = UUID.randomUUID();

        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(buildDocument(TicketStatus.OPEN, NOW.plusSeconds(7200), null)));
        TicketViewResponse onTrack = service.getTicketById(ticketId);
        assertThat(onTrack.slaStatus()).isEqualTo(SlaStatus.ON_TRACK);
        assertThat(onTrack.slaBreached()).isFalse();
        assertThat(onTrack.slaRemainingSeconds()).isEqualTo(7200L);

        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(
                                buildDocument(TicketStatus.ASSIGNED, NOW.plusSeconds(1800), null)));
        TicketViewResponse atRisk = service.getTicketById(ticketId);
        assertThat(atRisk.slaStatus()).isEqualTo(SlaStatus.AT_RISK);
        assertThat(atRisk.slaBreached()).isFalse();
        assertThat(atRisk.slaRemainingSeconds()).isEqualTo(1800L);

        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(
                                buildDocument(
                                        TicketStatus.IN_PROGRESS, NOW.minusSeconds(600), null)));
        TicketViewResponse breachedActive = service.getTicketById(ticketId);
        assertThat(breachedActive.slaStatus()).isEqualTo(SlaStatus.BREACHED);
        assertThat(breachedActive.slaBreached()).isTrue();
        assertThat(breachedActive.slaRemainingSeconds()).isEqualTo(-600L);

        Instant dueBeforeNow = NOW.minusSeconds(3600);
        Instant resolvedBeforeDue = dueBeforeNow.minusSeconds(900);
        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(
                                buildDocument(
                                        TicketStatus.RESOLVED, dueBeforeNow, resolvedBeforeDue)));
        TicketViewResponse met = service.getTicketById(ticketId);
        assertThat(met.slaStatus()).isEqualTo(SlaStatus.MET);
        assertThat(met.slaBreached()).isFalse();
        assertThat(met.slaRemainingSeconds()).isEqualTo(900L);

        Instant resolvedAfterDue = dueBeforeNow.plusSeconds(300);
        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(
                                buildDocument(
                                        TicketStatus.RESOLVED, dueBeforeNow, resolvedAfterDue)));
        TicketViewResponse breachedResolved = service.getTicketById(ticketId);
        assertThat(breachedResolved.slaStatus()).isEqualTo(SlaStatus.BREACHED);
        assertThat(breachedResolved.slaBreached()).isTrue();
        assertThat(breachedResolved.slaRemainingSeconds()).isEqualTo(-300L);

        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(
                        Optional.of(
                                buildDocument(TicketStatus.CLOSED, NOW.plusSeconds(600), null)));
        TicketViewResponse closedWithoutResolvedAt = service.getTicketById(ticketId);
        assertThat(closedWithoutResolvedAt.slaStatus()).isEqualTo(SlaStatus.MET);
        assertThat(closedWithoutResolvedAt.slaBreached()).isFalse();
    }

    @Test
    void getTicketByIdShouldThrowResourceNotFoundWhenMissing() {
        UUID ticketId = UUID.randomUUID();
        when(ticketSearchRepository.findByIdAndTenantId(ticketId, tenantId))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getTicketById(ticketId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining(ticketId.toString());
    }

    @Test
    void getQueueSummaryAndPagedResponseShouldBehaveAsExpected() {
        TicketQueueSummaryResponse expected =
                new TicketQueueSummaryResponse(3L, Map.of("OPEN", 3L), Map.of("HIGH", 3L), 1L);
        when(ticketSearchRepository.aggregateSummary(tenantId, NOW)).thenReturn(expected);

        TicketQueueSummaryResponse summary = service.getQueueSummary();

        assertThat(summary).isEqualTo(expected);
        verify(ticketSearchRepository).aggregateSummary(tenantId, NOW);

        PagedTicketResponse nullItems = new PagedTicketResponse(null, 0, 10, 0, 0);
        assertThat(nullItems.items()).isEmpty();
    }

    private TicketDocument buildDocument(
            TicketStatus status, Instant slaDueAt, Instant resolvedAt) {
        return TicketDocument.builder()
                .id(UUID.randomUUID())
                .tenantId(tenantId)
                .customerId(UUID.randomUUID())
                .customerEmail("customer@acme.test")
                .subject("Payment issue")
                .priority(TicketPriority.HIGH)
                .status(status)
                .createdAt(NOW.minusSeconds(3600))
                .slaDueAt(slaDueAt)
                .resolvedAt(resolvedAt)
                .updatedAt(NOW.minusSeconds(60))
                .build();
    }
}
