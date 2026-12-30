package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config;

import org.jspecify.annotations.NullMarked;
import org.springframework.boot.context.properties.ConfigurationProperties;

@NullMarked
@ConfigurationProperties(prefix = "app.query")
public record QueryProperties(
        String ticketsTopic, String ticketsIndex, long slaAtRiskThresholdMinutes) {

    private static final String DEFAULT_TICKETS_TOPIC = "triage-desk.command.tickets";
    private static final String DEFAULT_TICKETS_INDEX = "triage-desk-tickets";
    private static final long DEFAULT_SLA_AT_RISK_THRESHOLD_MINUTES = 60L;

    public QueryProperties {
        if (ticketsTopic == null || ticketsTopic.isBlank()) {
            ticketsTopic = DEFAULT_TICKETS_TOPIC;
        }
        if (ticketsIndex == null || ticketsIndex.isBlank()) {
            ticketsIndex = DEFAULT_TICKETS_INDEX;
        }
        if (slaAtRiskThresholdMinutes <= 0) {
            slaAtRiskThresholdMinutes = DEFAULT_SLA_AT_RISK_THRESHOLD_MINUTES;
        }
    }
}
