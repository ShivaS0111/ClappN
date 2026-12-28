package biz.craftline.server.feature.audit.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.audit.api.dto.AuditEventDTO;
import biz.craftline.server.feature.audit.domain.service.AuditEventService;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/audit-events")
@RequiredArgsConstructor
public class AuditEventController {

    private final AuditEventService auditEventService;

    @GetMapping
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<List<AuditEventDTO>>> list(
            @RequestParam(defaultValue = "50") int limit,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return APIResponse.success(auditEventService.listVisible(limit, from, to), "Audit events retrieved successfully");
    }
}
