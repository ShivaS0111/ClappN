package biz.craftline.server.feature.audit.domain.service;

import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.UserScopeContext;
import biz.craftline.server.config.security.UserScopeContextHolder;
import biz.craftline.server.feature.audit.api.dto.AuditEventDTO;
import biz.craftline.server.feature.audit.infra.entity.AuditEventEntity;
import biz.craftline.server.feature.audit.infra.repository.AuditEventRepository;
import biz.craftline.server.feature.membership.infra.repository.MembershipRepository;
import biz.craftline.server.feature.usermanagement.infra.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuditEventService {

    public static final String OUTCOME_SUCCESS = "SUCCESS";
    public static final String OUTCOME_DENIED = "DENIED";
    public static final String OUTCOME_FAILURE = "FAILURE";

    private final AuditEventRepository repository;
    private final SecurityContextService securityContextService;
    private final MembershipRepository membershipRepository;
    private final UserRepository userRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, String outcome, String detail) {
        record(action, outcome, null, null, null, null, null, detail);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String action,
            String outcome,
            String resourceType,
            String resourceId,
            String httpMethod,
            String path,
            Integer statusCode,
            String detail
    ) {
        record(action, outcome, resourceType, resourceId, httpMethod, path, statusCode, detail, null, null);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(
            String action,
            String outcome,
            String resourceType,
            String resourceId,
            String httpMethod,
            String path,
            Integer statusCode,
            String detail,
            Long businessId,
            Long storeId
    ) {
        try {
            UserScopeContext scope = UserScopeContextHolder.get();
            AuditEventEntity event = AuditEventEntity.builder()
                    .actorUserId(actorUserId(scope))
                    .actorEmail(actorEmail(scope))
                    .businessId(businessId != null ? businessId : (scope != null ? scope.getActiveBusinessId() : null))
                    .storeId(storeId != null ? storeId : (scope != null ? scope.getActiveStoreId() : null))
                    .action(trim(action, 64))
                    .resourceType(trim(resourceType, 64))
                    .resourceId(trim(resourceId, 64))
                    .httpMethod(trim(httpMethod, 16))
                    .path(trim(path, 255))
                    .statusCode(statusCode)
                    .outcome(trim(outcome, 16))
                    .detail(trim(detail, 1024))
                    .requestId(trim(MDC.get("requestId"), 64))
                    .build();
            repository.save(event);
            log.info("AUDIT action={} outcome={} actor={} path={} status={}",
                    event.getAction(), event.getOutcome(), event.getActorEmail(), event.getPath(), event.getStatusCode());
        } catch (Exception ex) {
            log.error("Failed to persist audit event action={} outcome={}", action, outcome, ex);
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordAuth(String action, String outcome, String email, Long userId, String detail) {
        try {
            Long resolvedUserId = userId != null ? userId : lookupUserId(email);
            AuditEventEntity event = AuditEventEntity.builder()
                    .actorUserId(resolvedUserId)
                    .actorEmail(trim(email, 255))
                    .action(trim(action, 64))
                    .resourceType("AUTH")
                    .outcome(trim(outcome, 16))
                    .detail(trim(detail, 1024))
                    .requestId(trim(MDC.get("requestId"), 64))
                    .build();
            repository.save(event);
            log.info("AUDIT action={} outcome={} actor={}", event.getAction(), event.getOutcome(), event.getActorEmail());
        } catch (Exception ex) {
            log.error("Failed to persist auth audit event action={} outcome={}", action, outcome, ex);
        }
    }

    @Transactional(readOnly = true)
    public List<AuditEventDTO> listVisible(int limit) {
        return listVisible(limit, null, null);
    }

    /** Lists visible events within the inclusive day range; a missing bound reuses the other one. */
    public List<AuditEventDTO> listVisible(int limit, LocalDate from, LocalDate to) {
        int size = Math.min(Math.max(limit, 1), 200);
        PageRequest page = PageRequest.of(0, size);
        boolean dated = from != null || to != null;
        LocalDate first = from != null ? from : to;
        LocalDate last = to != null ? to : from;
        if (dated && first.isAfter(last)) {
            LocalDate swap = first;
            first = last;
            last = swap;
        }
        LocalDateTime start = dated ? first.atStartOfDay() : null;
        LocalDateTime end = dated ? last.plusDays(1).atStartOfDay() : null;
        List<AuditEventEntity> rows;
        if (securityContextService.isSystemAdmin()) {
            rows = dated ? repository.findAllBetween(start, end, page)
                    : repository.findAllByOrderByOccurredAtDescIdDesc(page);
        } else {
            List<Long> businessIds = securityContextService.getAccessibleBusinessIds();
            if (businessIds == null) {
                rows = dated ? repository.findAllBetween(start, end, page)
                        : repository.findAllByOrderByOccurredAtDescIdDesc(page);
            } else if (businessIds.isEmpty()) {
                Long userId = currentUserIdOrNull();
                if (userId == null) {
                    rows = List.of();
                } else {
                    rows = dated ? repository.findByActorBetween(userId, start, end, page)
                            : repository.findByActorUserIdOrderByOccurredAtDescIdDesc(userId, page);
                }
            } else {
                rows = dated
                        ? repository.findVisibleForBusinessesBetween(businessIds, visibleActorIds(businessIds), start, end, page)
                        : repository.findVisibleForBusinesses(businessIds, visibleActorIds(businessIds), page);
            }
        }
        return rows.stream().map(this::toDto).toList();
    }

    private AuditEventDTO toDto(AuditEventEntity event) {
        return AuditEventDTO.builder()
                .id(event.getId())
                .occurredAt(event.getOccurredAt())
                .actorUserId(event.getActorUserId())
                .actorEmail(event.getActorEmail())
                .businessId(event.getBusinessId())
                .storeId(event.getStoreId())
                .action(event.getAction())
                .resourceType(event.getResourceType())
                .resourceId(event.getResourceId())
                .httpMethod(event.getHttpMethod())
                .path(event.getPath())
                .statusCode(event.getStatusCode())
                .outcome(event.getOutcome())
                .detail(event.getDetail())
                .requestId(event.getRequestId())
                .build();
    }

    private Long actorUserId(UserScopeContext scope) {
        if (scope != null && scope.getUserId() != null) {
            return scope.getUserId();
        }
        return currentUserIdOrNull();
    }

    private String actorEmail(UserScopeContext scope) {
        if (scope != null && scope.getEmail() != null) {
            return scope.getEmail();
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(String.valueOf(auth.getPrincipal()))) {
            return auth.getName();
        }
        return null;
    }

    private List<Long> visibleActorIds(List<Long> businessIds) {
        Set<Long> actorIds = new LinkedHashSet<>();
        Long currentUserId = currentUserIdOrNull();
        if (currentUserId != null) {
            actorIds.add(currentUserId);
        }
        membershipRepository.findByBusinessIdIn(businessIds).forEach(membership -> {
            if (membership.getUserId() != null) {
                actorIds.add(membership.getUserId());
            }
        });
        if (actorIds.isEmpty()) {
            actorIds.add(-1L);
        }
        return new ArrayList<>(actorIds);
    }

    private Long lookupUserId(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        try {
            return userRepository.findByEmail(email.trim()).map(user -> user.getId()).orElse(null);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Long currentUserIdOrNull() {
        try {
            return securityContextService.getCurrentUserId();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
