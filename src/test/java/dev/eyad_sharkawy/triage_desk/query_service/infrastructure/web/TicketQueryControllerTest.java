package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.eyad_sharkawy.triage_desk.common.domain.TicketPriority;
import dev.eyad_sharkawy.triage_desk.common.domain.TicketStatus;
import dev.eyad_sharkawy.triage_desk.common.exceptions.ResourceNotFoundException;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.PagedTicketResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketQueueSummaryResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketSearchCriteria;
import dev.eyad_sharkawy.triage_desk.query_service.application.dto.TicketViewResponse;
import dev.eyad_sharkawy.triage_desk.query_service.application.service.TicketQueryService;
import dev.eyad_sharkawy.triage_desk.query_service.domain.enums.SlaStatus;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security.SecurityConfig;
import dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security.TenantResolutionFilter;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@WebMvcTest(TicketQueryController.class)
@Import({SecurityConfig.class, TenantResolutionFilter.class, GlobalExceptionHandler.class})
class TicketQueryControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockitoBean private TicketQueryService ticketQueryService;
    @MockitoBean private JwtDecoder jwtDecoder;

    @Test
    void searchTicketsShouldReturn200WithMatchingTenantJwt() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();
        UUID agentId = UUID.randomUUID();

        TicketViewResponse view = buildViewResponse(ticketId, tenantId, agentId);
        PagedTicketResponse paged = new PagedTicketResponse(List.of(view), 0, 20, 1L, 1);

        when(ticketQueryService.searchTickets(
                        any(TicketSearchCriteria.class), eq(0), eq(20), eq("subject"), eq("asc")))
                .thenReturn(paged);

        mockMvc.perform(
                        get("/api/v1/acme/tickets")
                                .param("q", "billing")
                                .param("status", "OPEN")
                                .param("priority", "URGENT")
                                .param("assignedAgentId", agentId.toString())
                                .param("unassignedOnly", "false")
                                .param("slaBreached", "false")
                                .param("sortBy", "subject")
                                .param("sortDir", "asc")
                                .with(
                                        jwt().jwt(
                                                        builder ->
                                                                builder.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].id").value(ticketId.toString()))
                .andExpect(jsonPath("$.items[0].slaStatus").value("ON_TRACK"));

        TicketSearchCriteria expectedCriteria =
                new TicketSearchCriteria(
                        "billing",
                        Set.of(TicketStatus.OPEN),
                        Set.of(TicketPriority.URGENT),
                        agentId,
                        false,
                        false);
        verify(ticketQueryService)
                .searchTickets(eq(expectedCriteria), eq(0), eq(20), eq("subject"), eq("asc"));
    }

    @Test
    void getQueueSummaryAndGetTicketByIdShouldReturn200() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID ticketId = UUID.randomUUID();

        TicketQueueSummaryResponse summary =
                new TicketQueueSummaryResponse(4L, Map.of("OPEN", 4L), Map.of("HIGH", 4L), 1L);
        when(ticketQueryService.getQueueSummary()).thenReturn(summary);

        mockMvc.perform(
                        get("/api/v1/acme/tickets/summary")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalTickets").value(4))
                .andExpect(jsonPath("$.slaBreachCount").value(1));

        TicketViewResponse view = buildViewResponse(ticketId, tenantId, null);
        when(ticketQueryService.getTicketById(ticketId)).thenReturn(view);

        mockMvc.perform(
                        get("/api/v1/acme/tickets/" + ticketId)
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(ticketId.toString()))
                .andExpect(jsonPath("$.subject").value("Billing issue"));
    }

    @Test
    void shouldReturn401WhenUnauthenticatedAnd403WhenTenantMismatch() throws Exception {
        mockMvc.perform(get("/api/v1/acme/tickets")).andExpect(status().isUnauthorized());

        UUID tenantId = UUID.randomUUID();
        mockMvc.perform(
                        get("/api/v1/globex/tickets")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void shouldMapExceptionsToRfc7807ProblemDetails() throws Exception {
        UUID tenantId = UUID.randomUUID();
        UUID missingId = UUID.randomUUID();

        when(ticketQueryService.getTicketById(missingId))
                .thenThrow(new ResourceNotFoundException("Ticket not found: " + missingId));

        mockMvc.perform(
                        get("/api/v1/acme/tickets/" + missingId)
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        when(ticketQueryService.searchTickets(any(), eq(0), eq(20), eq("bad"), eq(null)))
                .thenThrow(new IllegalArgumentException("Unsupported sortBy field 'bad'"));

        mockMvc.perform(
                        get("/api/v1/acme/tickets")
                                .param("sortBy", "bad")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mockMvc.perform(
                        get("/api/v1/acme/tickets/not-a-uuid")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        when(ticketQueryService.getQueueSummary()).thenThrow(new RuntimeException("ES down"));

        mockMvc.perform(
                        get("/api/v1/acme/tickets/summary")
                                .with(
                                        jwt().jwt(
                                                        b ->
                                                                b.claim("tenant_slug", "acme")
                                                                        .claim(
                                                                                "tenant_id",
                                                                                tenantId
                                                                                        .toString()))))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500));

        GlobalExceptionHandler handler = new GlobalExceptionHandler();
        ProblemDetail noResource =
                handler.handleNoResourceFound(
                        new NoResourceFoundException(HttpMethod.GET, "/missing", "/missing"));
        assertThat(noResource.getStatus()).isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    private TicketViewResponse buildViewResponse(UUID ticketId, UUID tenantId, UUID agentId) {
        Instant now = Instant.parse("2026-12-31T12:00:00Z");
        return TicketViewResponse.builder()
                .id(ticketId)
                .tenantId(tenantId)
                .customerId(UUID.randomUUID())
                .customerEmail("customer@acme.test")
                .subject("Billing issue")
                .priority(TicketPriority.URGENT)
                .status(TicketStatus.OPEN)
                .assignedAgentId(agentId)
                .createdAt(now)
                .slaDueAt(now.plusSeconds(7200))
                .updatedAt(now)
                .slaRemainingSeconds(7200L)
                .slaBreached(false)
                .slaStatus(SlaStatus.ON_TRACK)
                .build();
    }
}
