package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.FIELD_ASSIGNED_AGENT_ID;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Component
@NullMarked
public class AssignmentFilterSpec implements TicketQuerySpec {
    @Override
    public void apply(BoolQuery.Builder bool, TicketSearchCriteria criteria, Instant now) {
        if (criteria.assignedAgentId() != null) {
            bool.filter(
                    f ->
                            f.term(
                                    t ->
                                            t.field(FIELD_ASSIGNED_AGENT_ID)
                                                    .value(criteria.assignedAgentId().toString())));
        } else if (Boolean.TRUE.equals(criteria.unassignedOnly())) {
            bool.mustNot(mn -> mn.exists(e -> e.field(FIELD_ASSIGNED_AGENT_ID)));
        }
    }
}
