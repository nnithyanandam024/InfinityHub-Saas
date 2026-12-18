package com.infinityhub.api.security;

import com.infinityhub.api.platform.TenantEntity;
import com.infinityhub.api.platform.TenantRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Validates JWT Bearer tokens, enforces Platform vs Tenant scope boundaries,
 * checks tenant activation status, and populates TenantContext for Hibernate filtering.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final TenantRepository tenantRepository;

    public JwtAuthenticationFilter(JwtService jwtService, TenantRepository tenantRepository) {
        this.jwtService = jwtService;
        this.tenantRepository = tenantRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        try {
            String authHeader = request.getHeader("Authorization");
            if (authHeader == null || !authHeader.startsWith("Bearer ")) {
                filterChain.doFilter(request, response);
                return;
            }

            String token = authHeader.substring(7).trim();
            AuthenticatedPrincipal principal;
            try {
                principal = jwtService.parseAndValidate(token);
            } catch (Exception ex) {
                writeError(response, HttpStatus.UNAUTHORIZED, "Invalid or expired access token");
                return;
            }

            String path = request.getRequestURI();

            // Zero-Trust Scope Enforcement
            if (isTenantBusinessPath(path) && principal.isPlatformScope()) {
                writeError(response, HttpStatus.FORBIDDEN,
                        "Platform Super Admin scope is forbidden from accessing tenant business data");
                return;
            }

            if (isPlatformAdminPath(path) && !principal.isPlatformScope()) {
                writeError(response, HttpStatus.FORBIDDEN,
                        "Tenant scope users cannot access platform administration endpoints");
                return;
            }

            // For tenant scope requests, verify tenant exists & is not suspended, then bind TenantContext
            if (principal.isTenantScope()) {
                TenantEntity tenant = tenantRepository.findById(principal.tenantId()).orElse(null);
                if (tenant == null) {
                    writeError(response, HttpStatus.UNAUTHORIZED, "Tenant account not found");
                    return;
                }
                if ("suspended".equalsIgnoreCase(tenant.getStatus())
                        || "canceled".equalsIgnoreCase(tenant.getStatus())) {
                    writeError(response, HttpStatus.LOCKED,
                            "Tenant account is " + tenant.getStatus() + ". Contact platform administrator.");
                    return;
                }
                TenantContext.setTenantId(principal.tenantId());
            }

            List<SimpleGrantedAuthority> authorities = List.of(
                    new SimpleGrantedAuthority("ROLE_" + principal.role().name()),
                    new SimpleGrantedAuthority("SCOPE_" + principal.scope().name())
            );
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);

            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private boolean isTenantBusinessPath(String path) {
        return path.startsWith("/api/v1/inventory")
                || path.startsWith("/api/v1/pos")
                || path.startsWith("/api/v1/team");
    }

    private boolean isPlatformAdminPath(String path) {
        return path.startsWith("/api/v1/admin");
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(
                "{\"status\":" + status.value()
                        + ",\"error\":\"" + status.getReasonPhrase()
                        + "\",\"message\":\"" + message.replace("\"", "'") + "\"}"
        );
    }
}
