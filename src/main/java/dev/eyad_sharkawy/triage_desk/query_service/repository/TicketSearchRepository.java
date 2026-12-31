package dev.eyad_sharkawy.triage_desk.query_service.repository;

import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.AGG_BY_PRIORITY;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.AGG_BY_STATUS;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.AGG_SLA_BREACHED;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.FIELD_PRIORITY;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.FIELD_STATUS;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.FIELD_TENANT_ID;
import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.activeSlaBreachedQuery;

import co.elastic.clients.elasticsearch._types.aggregations.Aggregation;
import co.elastic.clients.elasticsearch._types.aggregations.FilterAggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsAggregate;
import co.elastic.clients.elasticsearch._types.aggregations.StringTermsBucket;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySpec;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NullMarked;
import org.springframework.data.domain.Pageable;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchAggregation;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchAggregations;
import org.springframework.data.elasticsearch.client.elc.NativeQuery;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;
import org.springframework.stereotype.Repository;

@Repository
@NullMarked
@RequiredArgsConstructor
public class TicketSearchRepository {

    private final ElasticsearchOperations elasticsearchOperations;
    private final List<TicketQuerySpec> querySpecs;

    public SearchHits<TicketDocument> search(
            UUID tenantId, TicketSearchCriteria criteria, Pageable pageable, Instant now) {
        BoolQuery.Builder bool = baseTenantBoolQuery(tenantId);
        querySpecs.forEach(spec -> spec.apply(bool, criteria, now));

        NativeQuery query =
                NativeQuery.builder()
                        .withQuery(q -> q.bool(bool.build()))
                        .withPageable(pageable)
                        .build();

        return elasticsearchOperations.search(query, TicketDocument.class);
    }

    public Optional<TicketDocument> findByIdAndTenantId(UUID ticketId, UUID tenantId) {
        BoolQuery.Builder bool = baseTenantBoolQuery(tenantId);
        bool.filter(f -> f.ids(i -> i.values(ticketId.toString())));

        NativeQuery query =
                NativeQuery.builder()
                        .withQuery(q -> q.bool(bool.build()))
                        .withMaxResults(1)
                        .build();

        SearchHits<TicketDocument> hits =
                elasticsearchOperations.search(query, TicketDocument.class);
        return hits.stream().map(SearchHit::getContent).findFirst();
    }

    public TicketQueueSummaryResponse aggregateSummary(UUID tenantId, Instant now) {
        BoolQuery.Builder bool = baseTenantBoolQuery(tenantId);

        NativeQuery query =
                NativeQuery.builder()
                        .withQuery(q -> q.bool(bool.build()))
                        .withMaxResults(0)
                        .withAggregation(
                                AGG_BY_STATUS,
                                Aggregation.of(a -> a.terms(t -> t.field(FIELD_STATUS).size(10))))
                        .withAggregation(
                                AGG_BY_PRIORITY,
                                Aggregation.of(a -> a.terms(t -> t.field(FIELD_PRIORITY).size(10))))
                        .withAggregation(
                                AGG_SLA_BREACHED,
                                Aggregation.of(a -> a.filter(activeSlaBreachedQuery(now))))
                        .build();

        SearchHits<TicketDocument> hits =
                elasticsearchOperations.search(query, TicketDocument.class);

        Map<String, Long> byStatus = Map.of();
        Map<String, Long> byPriority = Map.of();
        long slaBreachCount = 0L;

        if (hits.getAggregations() instanceof ElasticsearchAggregations aggregations) {
            byStatus = extractStringTermsBuckets(aggregations, AGG_BY_STATUS);
            byPriority = extractStringTermsBuckets(aggregations, AGG_BY_PRIORITY);
            slaBreachCount = extractFilterDocCount(aggregations, AGG_SLA_BREACHED);
        }

        return new TicketQueueSummaryResponse(
                hits.getTotalHits(), byStatus, byPriority, slaBreachCount);
    }

    private BoolQuery.Builder baseTenantBoolQuery(UUID tenantId) {
        return new BoolQuery.Builder()
                .filter(f -> f.term(t -> t.field(FIELD_TENANT_ID).value(tenantId.toString())));
    }

    private Map<String, Long> extractStringTermsBuckets(
            ElasticsearchAggregations aggregations, String aggregationName) {
        ElasticsearchAggregation agg = aggregations.get(aggregationName);
        if (agg == null
                || agg.aggregation() == null
                || !agg.aggregation().getAggregate().isSterms()) {
            return Map.of();
        }
        StringTermsAggregate terms = agg.aggregation().getAggregate().sterms();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (StringTermsBucket bucket : terms.buckets().array()) {
            counts.put(bucket.key().stringValue(), bucket.docCount());
        }
        return counts;
    }

    private long extractFilterDocCount(
            ElasticsearchAggregations aggregations, String aggregationName) {
        ElasticsearchAggregation agg = aggregations.get(aggregationName);
        if (agg == null
                || agg.aggregation() == null
                || !agg.aggregation().getAggregate().isFilter()) {
            return 0L;
        }
        FilterAggregate filterAggregate = agg.aggregation().getAggregate().filter();
        return filterAggregate.docCount();
    }
}
