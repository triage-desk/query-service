package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.exceptions.TenantAccessDeniedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.servlet.HandlerExceptionResolver;

class TenantResolutionFilterTest {

    private HandlerExceptionResolver exceptionResolver;
    private TenantResolutionFilter filter;
    private FilterChain filterChain;

    @BeforeEach
    void setUp() {
        exceptionResolver = mock(HandlerExceptionResolver.class);
        filter = new TenantResolutionFilter(exceptionResolver);
        filterChain = mock(FilterChain.class);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
        MDC.clear();
    }

    @Test
    void shouldPassThroughNonTenantApiPaths() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/health");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(exceptionResolver, never()).resolveException(any(), any(), any(), any());
    }

    @Test
    void shouldPassThroughUnauthenticatedRequestsToSpringSecurity()
            throws ServletException, IOException {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        verify(exceptionResolver, never()).resolveException(any(), any(), any(), any());
    }

    @Test
    void shouldSetAndClearTenantContextAndMdcForValidJwt() throws ServletException, IOException {
        UUID tenantId = UUID.randomUUID();
        Jwt jwt = buildJwt("acme", tenantId.toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        MockHttpServletResponse response = new MockHttpServletResponse();

        doAnswer(
                        invocation -> {
                            assertThat(TenantContext.getTenantId()).isEqualTo(tenantId);
                            assertThat(MDC.get(TenantResolutionFilter.MDC_TENANT_SLUG_KEY))
                                    .isEqualTo("acme");
                            return null;
                        })
                .when(filterChain)
                .doFilter(request, response);

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(MDC.get(TenantResolutionFilter.MDC_TENANT_SLUG_KEY)).isNull();
    }

    @Test
    void shouldClearContextEvenWhenDownstreamThrows() throws ServletException, IOException {
        UUID tenantId = UUID.randomUUID();
        Jwt jwt = buildJwt("acme", tenantId.toString());
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        MockHttpServletResponse response = new MockHttpServletResponse();
        ServletException downstreamError = new ServletException("boom");
        doThrow(downstreamError).when(filterChain).doFilter(request, response);

        filter.doFilterInternal(request, response, filterChain);

        verify(exceptionResolver)
                .resolveException(eq(request), eq(response), isNull(), eq(downstreamError));
        assertThat(TenantContext.getTenantId()).isNull();
        assertThat(MDC.get(TenantResolutionFilter.MDC_TENANT_SLUG_KEY)).isNull();
    }

    @Test
    void shouldRejectWhenAuthenticationIsNotJwt() throws ServletException, IOException {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("user", "pass"));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        verify(exceptionResolver)
                .resolveException(
                        eq(request),
                        eq(response),
                        isNull(),
                        any(TenantAccessDeniedException.class));
    }

    @Test
    void shouldRejectWhenTenantSlugMissingOrMismatched() throws ServletException, IOException {
        UUID tenantId = UUID.randomUUID();
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtAuthenticationToken(buildJwt("globex", tenantId.toString())));

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilterInternal(request, response, filterChain);

        verify(filterChain, never()).doFilter(any(), any());
        verify(exceptionResolver)
                .resolveException(
                        eq(request),
                        eq(response),
                        isNull(),
                        any(TenantAccessDeniedException.class));
    }

    @Test
    void shouldRejectWhenTenantIdClaimMissingBlankOrInvalidUuid()
            throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/acme/tickets");

        for (String badTenantId : new String[] {null, "   ", "not-a-uuid"}) {
            SecurityContextHolder.getContext()
                    .setAuthentication(new JwtAuthenticationToken(buildJwt("acme", badTenantId)));
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilterInternal(request, response, filterChain);

            verify(filterChain, never()).doFilter(any(), any());
        }
        verify(exceptionResolver, times(3))
                .resolveException(
                        eq(request), any(), isNull(), any(TenantAccessDeniedException.class));
    }

    private Jwt buildJwt(String tenantSlug, String tenantId) {
        Map<String, Object> claims = new java.util.HashMap<>();
        claims.put("sub", "user-123");
        if (tenantSlug != null) {
            claims.put("tenant_slug", tenantSlug);
        }
        if (tenantId != null) {
            claims.put("tenant_id", tenantId);
        }
        return new Jwt(
                "token-value",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                claims);
    }
}
