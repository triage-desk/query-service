package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import static org.assertj.core.api.Assertions.assertThat;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TicketQuerySpecsTest {

    private static final Instant NOW = Instant.parse("2026-12-31T12:00:00Z");

    @Test
    void fullTextQuerySpecShouldSkipBlankAndApplyTrimmedMultiMatch() {
        FullTextQuerySpec spec = new FullTextQuerySpec();

        BoolQuery.Builder blankBool = new BoolQuery.Builder();
        spec.apply(
                blankBool,
                new TicketSearchCriteria("   ", Set.of(), Set.of(), null, null, null),
                NOW);
        assertThat(blankBool.build().must()).isEmpty();

        BoolQuery.Builder nullBool = new BoolQuery.Builder();
        spec.apply(
                nullBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null),
                NOW);
        assertThat(nullBool.build().must()).isEmpty();

        BoolQuery.Builder populatedBool = new BoolQuery.Builder();
        spec.apply(
                populatedBool,
                new TicketSearchCriteria("  payment failed ", Set.of(), Set.of(), null, null, null),
                NOW);
        BoolQuery built = populatedBool.build();
        assertThat(built.must()).hasSize(1);
        assertThat(built.must().getFirst().isMultiMatch()).isTrue();
        assertThat(built.must().getFirst().multiMatch().query()).isEqualTo("payment failed");
        assertThat(built.must().getFirst().multiMatch().fields())
                .containsExactly("subject^2", "customerEmail", "resolutionSummary");
    }

    @Test
    void statusAndPrioritySpecsShouldSkipEmptyAndFilterNonEmpty() {
        StatusFilterSpec statusSpec = new StatusFilterSpec();
        PriorityFilterSpec prioritySpec = new PriorityFilterSpec();

        BoolQuery.Builder emptyBool = new BoolQuery.Builder();
        TicketSearchCriteria emptyCriteria =
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null);
        statusSpec.apply(emptyBool, emptyCriteria, NOW);
        prioritySpec.apply(emptyBool, emptyCriteria, NOW);
        assertThat(emptyBool.build().filter()).isEmpty();

        BoolQuery.Builder filteredBool = new BoolQuery.Builder();
        TicketSearchCriteria populatedCriteria =
                new TicketSearchCriteria(
                        null,
                        Set.of(TicketStatus.OPEN, TicketStatus.ASSIGNED),
                        Set.of(TicketPriority.HIGH),
                        null,
                        null,
                        null);
        statusSpec.apply(filteredBool, populatedCriteria, NOW);
        prioritySpec.apply(filteredBool, populatedCriteria, NOW);

        BoolQuery built = filteredBool.build();
        assertThat(built.filter()).hasSize(2);
        assertThat(built.filter().get(0).terms().field()).isEqualTo("status");
        assertThat(built.filter().get(1).terms().field()).isEqualTo("priority");
    }

    @Test
    void assignmentFilterSpecShouldHandleAgentUnassignedAndNull() {
        AssignmentFilterSpec spec = new AssignmentFilterSpec();
        UUID agentId = UUID.randomUUID();

        BoolQuery.Builder agentBool = new BoolQuery.Builder();
        spec.apply(
                agentBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), agentId, true, null),
                NOW);
        BoolQuery builtAgent = agentBool.build();
        assertThat(builtAgent.filter()).hasSize(1);
        assertThat(builtAgent.filter().getFirst().term().field()).isEqualTo("assignedAgentId");
        assertThat(builtAgent.filter().getFirst().term().value().stringValue())
                .isEqualTo(agentId.toString());
        assertThat(builtAgent.mustNot()).isEmpty();

        BoolQuery.Builder unassignedBool = new BoolQuery.Builder();
        spec.apply(
                unassignedBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, true, null),
                NOW);
        BoolQuery builtUnassigned = unassignedBool.build();
        assertThat(builtUnassigned.filter()).isEmpty();
        assertThat(builtUnassigned.mustNot()).hasSize(1);
        assertThat(builtUnassigned.mustNot().getFirst().exists().field())
                .isEqualTo("assignedAgentId");

        BoolQuery.Builder noneBool = new BoolQuery.Builder();
        spec.apply(
                noneBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, false, null),
                NOW);
        BoolQuery builtNone = noneBool.build();
        assertThat(builtNone.filter()).isEmpty();
        assertThat(builtNone.mustNot()).isEmpty();
    }

    @Test
    void slaBreachedFilterSpecShouldHandleTrueFalseAndNull() {
        SlaBreachedFilterSpec spec = new SlaBreachedFilterSpec();

        BoolQuery.Builder breachedBool = new BoolQuery.Builder();
        spec.apply(
                breachedBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, true),
                NOW);
        BoolQuery builtBreached = breachedBool.build();
        assertThat(builtBreached.filter()).hasSize(1);
        assertThat(builtBreached.mustNot()).isEmpty();

        BoolQuery.Builder onTrackBool = new BoolQuery.Builder();
        spec.apply(
                onTrackBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, false),
                NOW);
        BoolQuery builtOnTrack = onTrackBool.build();
        assertThat(builtOnTrack.filter()).isEmpty();
        assertThat(builtOnTrack.mustNot()).hasSize(1);

        BoolQuery.Builder nullBool = new BoolQuery.Builder();
        spec.apply(
                nullBool,
                new TicketSearchCriteria(null, Set.of(), Set.of(), null, null, null),
                NOW);
        BoolQuery builtNull = nullBool.build();
        assertThat(builtNull.filter()).isEmpty();
        assertThat(builtNull.mustNot()).isEmpty();
    }

    @Test
    void dtosShouldDefensivelyHandleNullAndNonNullCollections() {
        TicketSearchCriteria nullCollections =
                new TicketSearchCriteria(null, null, null, null, null, null);
        assertThat(nullCollections.statuses()).isEmpty();
        assertThat(nullCollections.priorities()).isEmpty();

        TicketQueueSummaryResponse nullMaps = new TicketQueueSummaryResponse(0L, null, null, 0L);
        assertThat(nullMaps.byStatus()).isEmpty();
        assertThat(nullMaps.byPriority()).isEmpty();

        TicketQueueSummaryResponse populatedMaps =
                new TicketQueueSummaryResponse(5L, Map.of("OPEN", 3L), Map.of("HIGH", 2L), 1L);
        assertThat(populatedMaps.totalTickets()).isEqualTo(5L);
        assertThat(populatedMaps.byStatus()).containsEntry("OPEN", 3L);
        assertThat(populatedMaps.byPriority()).containsEntry("HIGH", 2L);
        assertThat(populatedMaps.slaBreachCount()).isEqualTo(1L);
    }
}
