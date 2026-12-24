package biz.craftline.server.feature.audit.application;

import biz.craftline.server.feature.audit.domain.service.AuditEventService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Locale;
import java.util.Set;

/**
 * Records mutating API calls and authorization failures after the request completes.
 * Request bodies are not stored, so passwords and payment secrets stay out of the audit table.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 49)
@RequiredArgsConstructor
public class AuditCaptureFilter extends OncePerRequestFilter {

    private static final Set<String> MUTATING = Set.of("POST", "PUT", "PATCH", "DELETE");
    private static final Set<String> SKIP_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/refresh-token",
            "/api/auth/validate"
    );

    private final AuditEventService auditEventService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/actuator")
                || path.startsWith("/swagger-ui")
                || path.startsWith("/v3/api-docs");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            filterChain.doFilter(request, response);
        } finally {
            capture(request, response);
        }
    }

    private void capture(HttpServletRequest request, HttpServletResponse response) {
        String method = request.getMethod() == null ? "" : request.getMethod().toUpperCase(Locale.ROOT);
        String path = request.getRequestURI();
        int status = response.getStatus();
        boolean mutating = MUTATING.contains(method);
        boolean denied = status == 401 || status == 403;
        if (!mutating && !denied) {
            return;
        }
        if (SKIP_PATHS.contains(path)) {
            return;
        }
        if ("GET".equals(method) && path.startsWith("/api/audit-events") && status < 400) {
            return;
        }
        String outcome = status >= 200 && status < 400
                ? AuditEventService.OUTCOME_SUCCESS
                : (denied ? AuditEventService.OUTCOME_DENIED : AuditEventService.OUTCOME_FAILURE);
        String action = denied && !mutating ? "ACCESS_DENIED" : method + " " + normalize(path);
        auditEventService.record(
                action,
                outcome,
                resourceType(path),
                resourceId(path),
                method,
                path,
                status,
                denied ? "Request denied" : null
        );
    }

    private static String normalize(String path) {
        if (path == null || path.isBlank()) {
            return "unknown";
        }
        return path.replaceAll("/\\d+", "/{id}");
    }

    private static String resourceType(String path) {
        if (path == null) {
            return null;
        }
        String[] parts = path.split("/");
        for (int i = 0; i < parts.length; i++) {
            if (("api".equals(parts[i]) || "store".equals(parts[i])) && i + 1 < parts.length && !parts[i + 1].isBlank()) {
                return parts[i + 1];
            }
        }
        return parts.length > 1 ? parts[1] : null;
    }

    private static String resourceId(String path) {
        if (path == null) {
            return null;
        }
        String[] parts = path.split("/");
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].matches("\\d+")) {
                return parts[i];
            }
        }
        return null;
    }
}
