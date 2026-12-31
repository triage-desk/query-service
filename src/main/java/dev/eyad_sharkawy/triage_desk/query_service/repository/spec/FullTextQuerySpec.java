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
        String rawQuery = criteria.query();
        if (rawQuery == null || rawQuery.isBlank()) {
            return;
        }

        String trimmedQuery = rawQuery.trim();
        bool.must(m -> m.multiMatch(mm -> mm.query(trimmedQuery).fields(SEARCH_FIELDS)));
    }
}
