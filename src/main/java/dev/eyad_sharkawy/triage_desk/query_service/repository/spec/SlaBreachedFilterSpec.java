package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Component
@NullMarked
public class SlaBreachedFilterSpec implements TicketQuerySpec {
    @Override
    public void apply(BoolQuery.Builder bool, TicketSearchCriteria criteria, Instant now) {
        if (Boolean.TRUE.equals(criteria.slaBreached())) {
            bool.filter(TicketQuerySupport.activeSlaBreachedQuery(now));
        } else if (Boolean.FALSE.equals(criteria.slaBreached())) {
            bool.mustNot(TicketQuerySupport.activeSlaBreachedQuery(now));
        }
    }
}
