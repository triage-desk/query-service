package dev.eyad_sharkawy.triage_desk.query_service.repository.spec;

import co.elastic.clients.elasticsearch._types.FieldValue;
import co.elastic.clients.elasticsearch._types.query_dsl.BoolQuery;
import co.elastic.clients.elasticsearch._types.query_dsl.Query;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.NullMarked;

@NullMarked
public final class TicketQuerySupport {

    public static final String FIELD_TENANT_ID = TicketDocument.Fields.tenantId;
    public static final String FIELD_STATUS = TicketDocument.Fields.status;
    public static final String FIELD_PRIORITY = TicketDocument.Fields.priority;
    public static final String FIELD_ASSIGNED_AGENT_ID = TicketDocument.Fields.assignedAgentId;
    public static final String FIELD_SLA_DUE_AT = TicketDocument.Fields.slaDueAt;
    public static final String FIELD_SUBJECT = TicketDocument.Fields.subject;
    public static final String FIELD_CUSTOMER_EMAIL = TicketDocument.Fields.customerEmail;
    public static final String FIELD_RESOLUTION_SUMMARY = TicketDocument.Fields.resolutionSummary;

    public static final List<String> SEARCH_FIELDS =
            List.of(FIELD_SUBJECT + "^2", FIELD_CUSTOMER_EMAIL, FIELD_RESOLUTION_SUMMARY);

    public static final String AGG_BY_STATUS = "by_status";
    public static final String AGG_BY_PRIORITY = "by_priority";
    public static final String AGG_SLA_BREACHED = "sla_breached";

    private TicketQuerySupport() {}

    public static void addEnumTermsFilter(
            BoolQuery.Builder bool, String field, Set<? extends Enum<?>> values) {
        if (values.isEmpty()) {
            return;
        }
        List<FieldValue> fieldValues = values.stream().map(v -> FieldValue.of(v.name())).toList();
        bool.filter(f -> f.terms(t -> t.field(field).terms(tv -> tv.value(fieldValues))));
    }

    public static Query activeSlaBreachedQuery(Instant now) {
        List<FieldValue> terminalStatuses =
                List.of(
                        FieldValue.of(TicketStatus.RESOLVED.name()),
                        FieldValue.of(TicketStatus.CLOSED.name()));

        return Query.of(
                q ->
                        q.bool(
                                b ->
                                        b.filter(
                                                        f ->
                                                                f.range(
                                                                        r ->
                                                                                r.date(
                                                                                        d ->
                                                                                                d.field(
                                                                                                                FIELD_SLA_DUE_AT)
                                                                                                        .lt(
                                                                                                                now
                                                                                                                        .toString()))))
                                                .mustNot(
                                                        mn ->
                                                                mn.terms(
                                                                        t ->
                                                                                t.field(
                                                                                                FIELD_STATUS)
                                                                                        .terms(
                                                                                                tv ->
                                                                                                        tv
                                                                                                                .value(
                                                                                                                        terminalStatuses))))));
    }
}
