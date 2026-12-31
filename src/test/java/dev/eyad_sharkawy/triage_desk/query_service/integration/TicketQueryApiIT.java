package dev.eyad_sharkawy.triage_desk.query_service.integration;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.query_service.domain.document.TicketDocument;
import dev.eyad_sharkawy.triage_desk.query_service.repository.TicketDocumentRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.test.web.servlet.MockMvc;

@AutoConfigureMockMvc
class TicketQueryApiIT extends AbstractQueryIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private TicketDocumentRepository ticketDocumentRepository;
    @Autowired private ElasticsearchOperations elasticsearchOperations;

    @BeforeEach
    void setUp() {
        ticketDocumentRepository.deleteAll();
        elasticsearchOperations.indexOps(TicketDocument.class).refresh();
    }

    @Test
    @DisplayName("Should enforce JWT tenant isolation and return live SLA projections via HTTP")
    void shouldServeTenantScopedSearchSummaryAndTicketById() throws Exception {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();
        Instant now = Instant.now();

        TicketDocument tenantATicket =
                TicketDocument.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantA)
                        .customerId(UUID.randomUUID())
                        .customerEmail("alice@acme.test")
                        .subject("Billing invoice failure")
                        .priority(TicketPriority.URGENT)
                        .status(TicketStatus.OPEN)
                        .slaDueAt(now.plus(3, ChronoUnit.HOURS))
                        .createdAt(now.minus(1, ChronoUnit.HOURS))
                        .updatedAt(now.minus(1, ChronoUnit.HOURS))
                        .build();

        TicketDocument tenantBTicket =
                TicketDocument.builder()
                        .id(UUID.randomUUID())
                        .tenantId(tenantB)
                        .customerId(UUID.randomUUID())
                        .customerEmail("eve@globex.test")
                        .subject("Billing invoice failure")
                        .priority(TicketPriority.URGENT)
                        .status(TicketStatus.OPEN)
                        .slaDueAt(now.minus(1, ChronoUnit.HOURS))
                        .createdAt(now.minus(3, ChronoUnit.HOURS))
                        .updatedAt(now.minus(3, ChronoUnit.HOURS))
                        .build();

        ticketDocumentRepository.saveAll(List.of(tenantATicket, tenantBTicket));
        elasticsearchOperations.indexOps(TicketDocument.class).refresh();

        mockMvc.perform(
                        get("/api/v1/acme/tickets")
                                .param("q", "Billing")
                                .param("sortBy", "subject")
                                .param("sortDir", "asc")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantA
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(tenantATicket.getId().toString()))
                .andExpect(jsonPath("$.items[0].slaStatus").value("ON_TRACK"))
                .andExpect(jsonPath("$.items[0].slaBreached").value(false));

        mockMvc.perform(
                        get("/api/v1/acme/tickets/" + tenantATicket.getId())
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantA
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(tenantATicket.getId().toString()));

        mockMvc.perform(
                        get("/api/v1/acme/tickets/" + tenantBTicket.getId())
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantA
                                                                                        .toString()))))
                .andExpect(status().isNotFound());

        mockMvc.perform(
                        get("/api/v1/acme/tickets/summary")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantA
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").value(1));

        mockMvc.perform(
                        get("/api/v1/globex/tickets")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantA
                                                                                        .toString()))))
                .andExpect(status().isForbidden());
    }
}
