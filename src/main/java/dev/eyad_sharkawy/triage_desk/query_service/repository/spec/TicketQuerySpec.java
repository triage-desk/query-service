package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import java.time.Instant;
import org.jspecify.annotations.NullMarked;

@NullMarked
@FunctionalInterface
public interface TicketQuerySpec {
    void apply(BoolQuery.Builder bool, TicketSearchCriteria criteria, Instant now);
}
