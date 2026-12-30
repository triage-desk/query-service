package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class QueryPropertiesTest {

    @Test
    void shouldApplyDefaultsWhenValuesAreBlankOrNonPositive() {
        QueryProperties properties = new QueryProperties("   ", "", 0L);

        assertThat(properties.ticketsTopic()).isEqualTo("triage-desk.command.tickets");
        assertThat(properties.ticketsIndex()).isEqualTo("triage-desk-tickets");
        assertThat(properties.slaAtRiskThresholdMinutes()).isEqualTo(60L);
    }

    @Test
    void shouldPreserveExplicitValidValues() {
        QueryProperties properties =
                new QueryProperties("custom.tickets.topic", "custom-tickets-index", 30L);

        assertThat(properties.ticketsTopic()).isEqualTo("custom.tickets.topic");
        assertThat(properties.ticketsIndex()).isEqualTo("custom-tickets-index");
        assertThat(properties.slaAtRiskThresholdMinutes()).isEqualTo(30L);
    }
}
