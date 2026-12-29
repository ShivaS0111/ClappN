package biz.craftline.server.feature.ordermanagement.api.controller;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.ordermanagement.application.service.DeliveryRules;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping("/api/delivery-rules")
@RequiredArgsConstructor
public class DeliveryRulesController {
    private final DeliveryRules rules;
    private final SecurityContextService security;
    private final BusinessActionAuthorization businessAuthorization;
    private final JdbcTemplate jdbc;

    public record Write(BigDecimal fee, List<String> areas) {}

    @GetMapping("/{storeId}")
    @RequirePermission("order.read")
    public ResponseEntity<APIResponse<DeliveryRules.Rule>> read(@PathVariable Long storeId) {
        security.validateStoreAccess(storeId);
        return APIResponse.success(rules.read(storeId), "Delivery rules loaded");
    }

    @PutMapping("/{storeId}")
    @RequirePermission("order.update")
    public ResponseEntity<APIResponse<DeliveryRules.Rule>> save(@PathVariable Long storeId, @RequestBody Write body) {
        security.validateStoreAccess(storeId);
        Long business = jdbc.queryForObject("SELECT business_id FROM store WHERE id=?", Long.class, storeId);
        businessAuthorization.require(business, "order.update");
        return APIResponse.success(rules.save(storeId, body == null ? null : body.fee(),
                body == null ? null : body.areas()), "Delivery rules saved");
    }
}
