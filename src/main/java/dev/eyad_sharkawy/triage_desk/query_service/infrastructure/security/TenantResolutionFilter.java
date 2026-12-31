package dev.eyad_sharkawy.triage_desk.query_service.infrastructure.security;

import dev.eyad_sharkawy.triage_desk.common.context.TenantContext;
import dev.eyad_sharkawy.triage_desk.common.exceptions.TenantAccessDeniedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NullMarked;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Slf4j
@Component
@NullMarked
@RequiredArgsConstructor
public class TenantResolutionFilter extends OncePerRequestFilter {

    public static final String MDC_TENANT_SLUG_KEY = "tenantSlug";
    private static final Pattern TENANT_URI_PATTERN =
            Pattern.compile("^/api/v1/([a-zA-Z0-9_-]+)(/.*)?$");

    @Qualifier("handlerExceptionResolver")
    private final HandlerExceptionResolver exceptionResolver;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Matcher matcher = TENANT_URI_PATTERN.matcher(request.getRequestURI());
        if (!matcher.matches()) {
            filterChain.doFilter(request, response);
            return;
        }

        String pathTenantSlug = matcher.group(1);

        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            UUID tenantId = resolveAndValidateTenantId(pathTenantSlug);
            MDC.put(MDC_TENANT_SLUG_KEY, pathTenantSlug);
            TenantContext.setTenantId(tenantId);
            filterChain.doFilter(request, response);
        } catch (Exception ex) {
            exceptionResolver.resolveException(request, response, null, ex);
        } finally {
            TenantContext.clear();
            MDC.remove(MDC_TENANT_SLUG_KEY);
        }
    }

    private UUID resolveAndValidateTenantId(String pathTenantSlug) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken jwtAuth)) {
            throw new TenantAccessDeniedException("Missing JWT authentication for tenant access");
        }

        Jwt jwt = jwtAuth.getToken();
        String jwtTenantSlug = jwt.getClaimAsString("tenant_slug");
        if (jwtTenantSlug == null || !jwtTenantSlug.equals(pathTenantSlug)) {
            log.warn(
                    "Tenant slug mismatch: JWT slug '{}' attempted access to '{}'",
                    jwtTenantSlug,
                    pathTenantSlug);
            throw new TenantAccessDeniedException(
                    "Access denied: Token tenant does not match requested tenant: "
                            + pathTenantSlug);
        }

        String jwtTenantIdStr = jwt.getClaimAsString("tenant_id");
        if (jwtTenantIdStr == null || jwtTenantIdStr.isBlank()) {
            throw new TenantAccessDeniedException(
                    "Access denied: Token is missing tenant_id claim");
        }

        try {
            return UUID.fromString(jwtTenantIdStr);
        } catch (IllegalArgumentException ex) {
            throw new TenantAccessDeniedException("Access denied: Invalid tenant_id claim format");
        }
    }
}
