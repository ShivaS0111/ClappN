package biz.craftline.server.feature.publicsite.api.controller;

import biz.craftline.server.feature.publicsite.api.dto.PublicSiteSettingDTO;
import biz.craftline.server.feature.publicsite.application.service.PublicSiteSettingService;
import biz.craftline.server.feature.usermanagement.domain.service.RBACService;
import biz.craftline.server.util.APIResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PublicSiteSettingController {

    private final PublicSiteSettingService settingService;
    private final RBACService rbacService;

    @GetMapping("/api/public/site-settings")
    public ResponseEntity<APIResponse<PublicSiteSettingDTO>> publicSettings() {
        return APIResponse.success(settingService.current());
    }

    @GetMapping("/api/admin/site-settings")
    public ResponseEntity<APIResponse<PublicSiteSettingDTO>> adminSettings() {
        if (!rbacService.currentUserHasRole("SYSTEM_ADMIN")) {
            return APIResponse.error("Only Clapp admin can read public site settings", HttpStatus.FORBIDDEN);
        }
        return APIResponse.success(settingService.current());
    }

    @PutMapping("/api/admin/site-settings")
    public ResponseEntity<APIResponse<PublicSiteSettingDTO>> saveAdminSettings(@RequestBody PublicSiteSettingDTO request) {
        if (!rbacService.currentUserHasRole("SYSTEM_ADMIN")) {
            return APIResponse.error("Only Clapp admin can change public site settings", HttpStatus.FORBIDDEN);
        }
        try {
            return APIResponse.success(settingService.save(request), "Public site settings saved");
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }
}
