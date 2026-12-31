package dev.eyad_sharkawy.triage_desk.query_service.domain.document;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.DateFormat;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.InnerField;
import org.springframework.data.elasticsearch.annotations.MultiField;
import org.springframework.data.elasticsearch.annotations.Setting;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldNameConstants
@Document(
        indexName = "#{@environment.getProperty('app.query.tickets-index', 'triage-desk-tickets')}")
@Setting(shards = 1, replicas = 0)
public class TicketDocument {

    @Id private UUID id;

    @Field(type = FieldType.Keyword)
    private UUID tenantId;

    @Field(type = FieldType.Keyword)
    private UUID customerId;

    @Field(type = FieldType.Keyword)
    private String customerEmail;

    @MultiField(
            mainField = @Field(type = FieldType.Text),
            otherFields = @InnerField(suffix = "keyword", type = FieldType.Keyword))
    private String subject;

    @Field(type = FieldType.Keyword)
    private TicketPriority priority;

    @Field(type = FieldType.Keyword)
    private TicketStatus status;

    @Field(type = FieldType.Keyword)
    private @Nullable UUID assignedAgentId;

    @Field(type = FieldType.Keyword)
    private @Nullable UUID resolvedBy;

    @Field(type = FieldType.Text)
    private @Nullable String resolutionSummary;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private Instant createdAt;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private Instant slaDueAt;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private @Nullable Instant assignedAt;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private @Nullable Instant resolvedAt;

    @Field(type = FieldType.Date, format = DateFormat.date_time)
    private Instant updatedAt;
}
