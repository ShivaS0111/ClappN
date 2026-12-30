package biz.craftline.server.config.security;

import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * After an invite login, only password change, session refresh and logout stay available
 * until the temporary password is replaced.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE - 40)
@RequiredArgsConstructor
public class MustChangePasswordFilter extends OncePerRequestFilter {

    private static final Set<String> ALLOWED = Set.of(
            "/api/auth/change-password",
            "/api/auth/logout",
            "/api/auth/refresh-token",
            "/api/auth/refresh",
            "/api/auth/validate",
            "/api/me/context"
    );

    private final UserRepository users;

    @Override
    protected void doFilterInternal(@Nonnull HttpServletRequest request,
                                    @Nonnull HttpServletResponse response,
                                    @Nonnull FilterChain filterChain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && auth.getName() != null
                && !"anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
            String path = request.getRequestURI();
            String contextPath = request.getContextPath();
            if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
                path = path.substring(contextPath.length());
            }
            boolean mustChange = users.findByEmail(auth.getName())
                    .map(user -> user.isMustChangePassword())
                    .orElse(false);
            if (mustChange && !ALLOWED.contains(path)) {
                response.setStatus(HttpStatus.FORBIDDEN.value());
                response.setContentType("application/json");
                response.getWriter().write("{\"success\":false,\"message\":\"Set a new password before continuing\",\"status\":403}");
                return;
            }
        }
        filterChain.doFilter(request, response);
    }
}
