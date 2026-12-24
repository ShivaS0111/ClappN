package biz.craftline.server.config.security;

import biz.craftline.server.feature.audit.domain.service.AuditEventService;
import biz.craftline.server.feature.usermanagement.domain.service.RBACService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * AOP Aspect to enforce @RequirePermission annotation
 * This aspect intercepts method calls annotated with @RequirePermission
 * and checks if the current user has the required permission.
 */
@Aspect
@Component
@RequiredArgsConstructor
@Slf4j
public class RequirePermissionAspect {

    private final RBACService rbacService;
    private final OperationalAccess operations;
    private final AuditEventService auditEventService;

    /**
     * Intercepts methods annotated with @RequirePermission
     */
    @Around("@annotation(requirePermission)")
    public Object checkPermission(ProceedingJoinPoint joinPoint, RequirePermission requirePermission) throws Throwable {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();

        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
            log.warn("Unauthenticated access attempt to method requiring permission: {}", requirePermission.value());
            auditEventService.record("PERMISSION_DENIED", AuditEventService.OUTCOME_DENIED,
                    "PERMISSION", requirePermission.value(), null, signature(joinPoint), 403,
                    "Authentication required");
            throw new AccessDeniedException("Authentication required");
        }

        String username = auth.getName();
        String requiredPermission = requirePermission.value();
        // Prefer request-scoped DB permissions (UserScopeFilter); fall back to RBACService
        boolean hasPermission = rbacService.currentUserHasPermission(requiredPermission);

        if (!hasPermission) {
            log.warn("User '{}' denied access to method requiring permission: {}", username, requiredPermission);
            auditEventService.record("PERMISSION_DENIED", AuditEventService.OUTCOME_DENIED,
                    "PERMISSION", requiredPermission, null, signature(joinPoint), 403,
                    "Required permission: " + requiredPermission);
            throw new AccessDeniedException(
                String.format("Access denied. Required permission: %s", requiredPermission)
            );
        }

        if (requiredPermission.matches("(brand|category)[.](create|update|delete)")) {
            operations.checkCatalogWorkspace();
        }
        log.debug("User '{}' granted access to method with permission: {}", username, requiredPermission);
        return joinPoint.proceed();
    }

    private static String signature(ProceedingJoinPoint joinPoint) {
        return joinPoint.getSignature() != null ? joinPoint.getSignature().toShortString() : null;
    }

    /**
     * Intercepts classes annotated with @RequirePermission
     */
    @Around("@within(requirePermission) && execution(public * *(..))")
    public Object checkClassPermission(ProceedingJoinPoint joinPoint, RequirePermission requirePermission) throws Throwable {
        return checkPermission(joinPoint, requirePermission);
    }
}
