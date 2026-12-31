package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.FIELD_PRIORITY;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Component
@NullMarked
public class PriorityFilterSpec implements TicketQuerySpec {
    @Override
    public void apply(BoolQuery.Builder bool, TicketSearchCriteria criteria, Instant now) {
        TicketQuerySupport.addEnumTermsFilter(bool, FIELD_PRIORITY, criteria.priorities());
    }
}
