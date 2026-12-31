package dev.eyad_sharkawy.triage_desk.query_service.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregate;
import co.elastic.clients.elasticsearch._types.aggregations.FilterAggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsAggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.AssignmentFilterSpec;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.FullTextQuerySpec;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.PriorityFilterSpec;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.SlaBreachedFilterSpec;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.StatusFilterSpec;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchAggregations;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;

class TicketSearchRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");

    private ElasticsearchOperations elasticsearchOperations;
    private TicketSearchRepository repository;

    @BeforeEach
    void setUp() {
        elasticsearchOperations = mock(ElasticsearchOperations.class);
        repository =
                new TicketSearchRepository(
                        elasticsearchOperations,
                        List.of(
                                new FullTextQuerySpec(),
                                new StatusFilterSpec(),
                                new PriorityFilterSpec(),
                                new AssignmentFilterSpec(),
                                new SlaBreachedFilterSpec()));
    }

    @Test
    @SuppressWarnings("unchecked")
    void searchShouldAlwaysIncludeMandatoryTenantFilterAndApplySpecs() {
        UUID tenantId = UUID.randomUUID();
        Pageable pageable = PageRequest.of(0, 20);
        TicketSearchCriteria criteria =
                new TicketSearchCriteria(
                        "invoice",
                        Set.of(TicketStatus.OPEN),
                        Set.of(TicketPriority.URGENT),
                        null,
                        true,
                        true);
        SearchHits<TicketDocument> expectedHits = mock(SearchHits.class);
        when(elasticsearchOperations.search(any(NativeQuery.class), eq(TicketDocument.class)))
                .thenReturn(expectedHits);

        SearchHits<TicketDocument> result = repository.search(tenantId, criteria, pageable, NOW);

        assertThat(result).isSameAs(expectedHits);
        ArgumentCaptor<NativeQuery> queryCaptor = ArgumentCaptor.forClass(NativeQuery.class);
        verify(elasticsearchOperations).search(queryCaptor.capture(), eq(TicketDocument.class));

        NativeQuery captured = queryCaptor.getValue();
        assertThat(captured.getPageable()).isEqualTo(pageable);
        BoolQuery bool = captured.getQuery().bool();
        assertThat(bool.filter())
                .anySatisfy(
                        q -> {
                            assertThat(q.isTerm()).isTrue();
                            assertThat(q.term().field()).isEqualTo("tenantId");
                            assertThat(q.term().value().stringValue())
                                    .isEqualTo(tenantId.toString());
                        });
        assertThat(bool.must()).hasSize(1);
        assertThat(bool.filter()).hasSize(4);
        assertThat(bool.mustNot()).hasSize(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByIdAndTenantIdShouldFilterByBothTenantAndIds() {
        UUID ticketId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        TicketDocument doc = TicketDocument.builder().id(ticketId).tenantId(tenantId).build();

        SearchHit<TicketDocument> hit = mock(SearchHit.class);
        when(hit.getContent()).thenReturn(doc);
        SearchHits<TicketDocument> hits = mock(SearchHits.class);
        when(hits.stream()).thenReturn(java.util.stream.Stream.of(hit));
        when(elasticsearchOperations.search(any(NativeQuery.class), eq(TicketDocument.class)))
                .thenReturn(hits);

        Optional<TicketDocument> found = repository.findByIdAndTenantId(ticketId, tenantId);

        assertThat(found).contains(doc);
        ArgumentCaptor<NativeQuery> queryCaptor = ArgumentCaptor.forClass(NativeQuery.class);
        verify(elasticsearchOperations).search(queryCaptor.capture(), eq(TicketDocument.class));

        NativeQuery captured = queryCaptor.getValue();
        assertThat(captured.getMaxResults()).isEqualTo(1);
        BoolQuery bool = captured.getQuery().bool();
        assertThat(bool.filter()).hasSize(2);
        assertThat(bool.filter().get(0).term().field()).isEqualTo("tenantId");
        assertThat(bool.filter().get(0).term().value().stringValue())
                .isEqualTo(tenantId.toString());
        assertThat(bool.filter().get(1).ids().values()).containsExactly(ticketId.toString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void findByIdAndTenantIdShouldReturnEmptyWhenNotFound() {
        SearchHits<TicketDocument> emptyHits = mock(SearchHits.class);
        when(emptyHits.stream()).thenReturn(java.util.stream.Stream.empty());
        when(elasticsearchOperations.search(any(NativeQuery.class), eq(TicketDocument.class)))
                .thenReturn(emptyHits);

        Optional<TicketDocument> found =
                repository.findByIdAndTenantId(UUID.randomUUID(), UUID.randomUUID());

        assertThat(found).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aggregateSummaryShouldExtractBucketsAndBreachCount() {
        UUID tenantId = UUID.randomUUID();

        Aggregate statusAgg =
                Aggregate.of(
                        a ->
                                a.sterms(
                                        StringTermsAggregate.of(
                                                st ->
                                                        st.buckets(
                                                                b ->
                                                                        b.array(
                                                                                List.of(
                                                                                        StringTermsBucket
                                                                                                .of(
                                                                                                        sb ->
                                                                                                                sb.key(
                                                                                                                                k ->
                                                                                                                                        k
                                                                                                                                                .stringValue(
                                                                                                                                                        "OPEN"))
                                                                                                                        .docCount(
                                                                                                                                4L)),
                                                                                        StringTermsBucket
                                                                                                .of(
                                                                                                        sb ->
                                                                                                                sb.key(
                                                                                                                                k ->
                                                                                                                                        k
                                                                                                                                                .stringValue(
                                                                                                                                                        "RESOLVED"))
                                                                                                                        .docCount(
                                                                                                                                2L))))))));

        Aggregate priorityAgg =
                Aggregate.of(
                        a ->
                                a.sterms(
                                        StringTermsAggregate.of(
                                                st ->
                                                        st.buckets(
                                                                b ->
                                                                        b.array(
                                                                                List.of(
                                                                                        StringTermsBucket
                                                                                                .of(
                                                                                                        sb ->
                                                                                                                sb.key(
                                                                                                                                k ->
                                                                                                                                        k
                                                                                                                                                .stringValue(
                                                                                                                                                        "URGENT"))
                                                                                                                        .docCount(
                                                                                                                                1L))))))));

        Aggregate breachAgg = Aggregate.of(a -> a.filter(FilterAggregate.of(f -> f.docCount(3L))));

        ElasticsearchAggregations aggregations =
                new ElasticsearchAggregations(
                        Map.of(
                                TicketQuerySupport.AGG_BY_STATUS, statusAgg,
                                TicketQuerySupport.AGG_BY_PRIORITY, priorityAgg,
                                TicketQuerySupport.AGG_SLA_BREACHED, breachAgg));

        SearchHits<TicketDocument> hits = mock(SearchHits.class);
        when(hits.getTotalHits()).thenReturn(6L);
        doReturn(aggregations).when(hits).getAggregations();
        when(elasticsearchOperations.search(any(NativeQuery.class), eq(TicketDocument.class)))
                .thenReturn(hits);

        TicketQueueSummaryResponse summary = repository.aggregateSummary(tenantId, NOW);

        assertThat(summary.totalTickets()).isEqualTo(6L);
        assertThat(summary.byStatus()).containsEntry("OPEN", 4L).containsEntry("RESOLVED", 2L);
        assertThat(summary.byPriority()).containsEntry("URGENT", 1L);
        assertThat(summary.slaBreachCount()).isEqualTo(3L);

        ArgumentCaptor<NativeQuery> queryCaptor = ArgumentCaptor.forClass(NativeQuery.class);
        verify(elasticsearchOperations).search(queryCaptor.capture(), eq(TicketDocument.class));
        NativeQuery captured = queryCaptor.getValue();
        assertThat(captured.getMaxResults()).isZero();
        assertThat(captured.getAggregations())
                .containsKeys(
                        TicketQuerySupport.AGG_BY_STATUS,
                        TicketQuerySupport.AGG_BY_PRIORITY,
                        TicketQuerySupport.AGG_SLA_BREACHED);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aggregateSummaryShouldHandleNullOrMismatchedAggregationsGracefully() {
        UUID tenantId = UUID.randomUUID();
        SearchHits<TicketDocument> hits = mock(SearchHits.class);
        when(hits.getTotalHits()).thenReturn(0L);
        when(hits.getAggregations()).thenReturn(null);
        when(elasticsearchOperations.search(any(NativeQuery.class), eq(TicketDocument.class)))
                .thenReturn(hits);

        TicketQueueSummaryResponse emptySummary = repository.aggregateSummary(tenantId, NOW);

        assertThat(emptySummary.totalTickets()).isZero();
        assertThat(emptySummary.byStatus()).isEmpty();
        assertThat(emptySummary.byPriority()).isEmpty();
        assertThat(emptySummary.slaBreachCount()).isZero();

        Aggregate wrongTypeAgg =
                Aggregate.of(a -> a.filter(FilterAggregate.of(f -> f.docCount(1L))));
        ElasticsearchAggregations mismatchedAggregations =
                new ElasticsearchAggregations(
                        Map.of(
                                TicketQuerySupport.AGG_BY_STATUS,
                                wrongTypeAgg,
                                TicketQuerySupport.AGG_SLA_BREACHED,
                                Aggregate.of(
                                        a ->
                                                a.sterms(
                                                        StringTermsAggregate.of(
                                                                st ->
                                                                        st.buckets(
                                                                                b ->
                                                                                        b.array(
                                                                                                List
                                                                                                        .of())))))));
        doReturn(mismatchedAggregations).when(hits).getAggregations();

        TicketQueueSummaryResponse mismatchedSummary = repository.aggregateSummary(tenantId, NOW);
        assertThat(mismatchedSummary.byStatus()).isEmpty();
        assertThat(mismatchedSummary.byPriority()).isEmpty();
        assertThat(mismatchedSummary.slaBreachCount()).isZero();
    }
}
