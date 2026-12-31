package dev.eyad_sharkawy.triage_desk.query_service.integration;

import static org.assertj.core.api.Assertions.assertThat;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketSearchRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHits;

class TicketSearchTenantIsolationIT extends AbstractQueryIntegrationTest {

    @Autowired private TicketDocumentRepository ticketDocumentRepository;
    @Autowired private TicketSearchRepository ticketSearchRepository;
    @Autowired private ElasticsearchOperations elasticsearchOperations;

    @BeforeEach
    void setUp() {
        ticketDocumentRepository.deleteAll();
        elasticsearchOperations.indexOps(TicketDocument.class).refresh();
    }

    @Test
    @DisplayName("Should isolate search, findById, and summary aggregations strictly by tenantId")
    void shouldIsolateAllQueriesByTenantId() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        UUID agentA = UUID.randomUUID();
        Instant now = Instant.now();

        TicketDocument tenantABreached =
                TicketDocument.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantA)
                        .customerId(UUID.randomUUID())
                        .customerEmail("alice@acme.test")
                        .subject("Billing invoice failure")
                        .priority(TicketPriority.URGENT)
                        .status(TicketStatus.OPEN)
                        .slaDueAt(now.minus(1, ChronoUnit.HOURS))
                        .createdAt(now.minus(5, ChronoUnit.HOURS))
                        .updatedAt(now.minus(5, ChronoUnit.HOURS))
                        .build();

        TicketDocument tenantAAssigned =
                TicketDocument.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantA)
                        .customerId(UUID.randomUUID())
                        .customerEmail("bob@acme.test")
                        .subject("Login SSO redirect loop")
                        .priority(TicketPriority.HIGH)
                        .status(TicketStatus.ASSIGNED)
                        .assignedAgentId(agentA)
                        .assignedAt(now.minus(30, ChronoUnit.MINUTES))
                        .slaDueAt(now.plus(6, ChronoUnit.HOURS))
                        .createdAt(now.minus(1, ChronoUnit.HOURS))
                        .updatedAt(now.minus(30, ChronoUnit.MINUTES))
                        .build();

        TicketDocument tenantBMatchingSubject =
                TicketDocument.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantB)
                        .customerId(UUID.randomUUID())
                        .customerEmail("eve@globex.test")
                        .subject("Billing invoice failure")
                        .priority(TicketPriority.URGENT)
                        .status(TicketStatus.OPEN)
                        .slaDueAt(now.minus(2, ChronoUnit.HOURS))
                        .createdAt(now.minus(4, ChronoUnit.HOURS))
                        .updatedAt(now.minus(4, ChronoUnit.HOURS))
                        .build();

        ticketDocumentRepository.saveAll(
                List.of(tenantABreached, tenantAAssigned, tenantBMatchingSubject));
        elasticsearchOperations.indexOps(TicketDocument.class).refresh();

        // 1. Full-text + status + priority + unassigned + SLA breached search scoped to Tenant A
        TicketSearchCriteria criteria =
                new TicketSearchCriteria(
                        "Billing",
                        Set.of(TicketStatus.OPEN),
                        Set.of(TicketPriority.URGENT),
                        null,
                        true,
                        true);
        SearchHits<TicketDocument> hits =
                ticketSearchRepository.search(tenantA, criteria, PageRequest.of(0, 10), now);

        assertThat(hits.getTotalHits()).isEqualTo(1);
        assertThat(hits.getSearchHits())
                .extracting(SearchHit::getContent)
                .extracting(TicketDocument::getId)
                .containsExactly(tenantABreached.getId());

        // 2. Assigned agent filter scoped to Tenant A
        TicketSearchCriteria agentCriteria =
                new TicketSearchCriteria(null, Set.of(), Set.of(), agentA, null, null);
        SearchHits<TicketDocument> agentHits =
                ticketSearchRepository.search(tenantA, agentCriteria, PageRequest.of(0, 10), now);
        assertThat(agentHits.getTotalHits()).isEqualTo(1);
        assertThat(agentHits.getSearchHits().getFirst().getContent().getId())
                .isEqualTo(tenantAAssigned.getId());

        // 3. Cross-tenant findByIdAndTenantId must return empty
        assertThat(
                        ticketSearchRepository.findByIdAndTenantId(
                                tenantBMatchingSubject.getId(), tenantA))
                .isEmpty();
        assertThat(ticketSearchRepository.findByIdAndTenantId(tenantABreached.getId(), tenantA))
                .isPresent();

        // 4. Summary aggregation must only count Tenant A's 2 tickets
        TicketQueueSummaryResponse summary = ticketSearchRepository.aggregateSummary(tenantA, now);
        assertThat(summary.totalTickets()).isEqualTo(2);
        assertThat(summary.slaBreachCount()).isEqualTo(1);
        assertThat(summary.byStatus()).containsEntry("OPEN", 1L).containsEntry("ASSIGNED", 1L);
        assertThat(summary.byPriority()).containsEntry("URGENT", 1L).containsEntry("HIGH", 1L);

        // 5. Sorting on @MultiField subject.keyword (ASC and DESC)
        TicketSearchCriteria allCriteria =
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null);
        SearchHits<TicketDocument> ascHits =
                ticketSearchRepository.search(
                        tenantA,
                        allCriteria,
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.ASC, "subject.keyword")),
                        now);
        assertThat(ascHits.getSearchHits())
                .extracting(SearchHit::getContent)
                .extracting(TicketDocument::getSubject)
                .containsExactly("Billing invoice failure", "Login SSO redirect loop");

        SearchHits<TicketDocument> descHits =
                ticketSearchRepository.search(
                        tenantA,
                        allCriteria,
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "subject.keyword")),
                        now);
        assertThat(descHits.getSearchHits())
                .extracting(SearchHit::getContent)
                .extracting(TicketDocument::getSubject)
                .containsExactly("Login SSO redirect loop", "Billing invoice failure");
    }
}
