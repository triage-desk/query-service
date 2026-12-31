package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import static dev.eyad_sharkawy.triage_desk.query_service.repository.spec.TicketQuerySupport.SEARCH_FIELDS;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import org.jspecify.annotations.NullMarked;
import org.springframework.stereotype.Component;

@Component
@NullMarked
public class FullTextQuerySpec implements TicketQuerySpec {

    @Override
    public void apply(BoolQuery.Builder bool, TicketSearchCriteria criteria, Instant now) {
        if (criteria.query() == null || criteria.query().isBlank()) {
            return;
        }

        bool.must(m -> m.multiMatch(mm -> mm.query(criteria.query().trim()).fields(SEARCH_FIELDS)));
    }
}
