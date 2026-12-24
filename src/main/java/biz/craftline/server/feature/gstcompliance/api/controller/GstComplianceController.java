package biz.craftline.server.feature.gstcompliance.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.gstcompliance.api.dto.BusinessGstConfigDTO;
import biz.craftline.server.feature.gstcompliance.api.dto.PlatformGstConfigDTO;
import biz.craftline.server.feature.gstcompliance.application.GstComplianceService;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/gst")
@RequiredArgsConstructor
public class GstComplianceController {
    private final GstComplianceService gstComplianceService;

    @GetMapping("/platform")
    @RequirePermission("tax.reports")
    public ResponseEntity<APIResponse<PlatformGstConfigDTO>> platform() {
        return APIResponse.success(gstComplianceService.platformConfig());
    }

    @PutMapping("/platform")
    @RequirePermission("tax.manage")
    public ResponseEntity<APIResponse<PlatformGstConfigDTO>> savePlatform(@RequestBody PlatformGstConfigDTO request) {
        try {
            return APIResponse.success(gstComplianceService.savePlatform(request), "Platform GST configuration saved");
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }

    @GetMapping("/business/{businessId}")
    public ResponseEntity<APIResponse<BusinessGstConfigDTO>> business(
            @PathVariable Long businessId,
            @RequestParam(required = false) Long storeId) {
        return APIResponse.success(gstComplianceService.businessConfig(businessId, storeId));
    }

    @PutMapping("/business/{businessId}")
    public ResponseEntity<APIResponse<BusinessGstConfigDTO>> saveBusiness(
            @PathVariable Long businessId,
            @RequestBody BusinessGstConfigDTO request) {
        try {
            return APIResponse.success(gstComplianceService.saveBusiness(businessId, request), "Business GST configuration saved");
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }
}
