package biz.craftline.server.feature.businessstore.api.controller;

import biz.craftline.server.feature.businessstore.api.dto.PublicBusinessSignupResponse;
import biz.craftline.server.feature.businessstore.api.dto.PublicBusinessTypeResponse;
import biz.craftline.server.feature.businessstore.api.request.PublicBusinessSignupRequest;
import biz.craftline.server.feature.businessstore.application.service.PublicBusinessSignupService;
import biz.craftline.server.util.APIResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicBusinessSignupController {

    private final PublicBusinessSignupService signupService;

    @GetMapping("/business-types")
    public ResponseEntity<APIResponse<List<PublicBusinessTypeResponse>>> businessTypes() {
        return APIResponse.success(signupService.listBusinessTypes());
    }

    @PostMapping("/business-signup")
    public ResponseEntity<APIResponse<PublicBusinessSignupResponse>> signup(
            @Valid @RequestBody PublicBusinessSignupRequest request) {
        return APIResponse.success(signupService.signup(request), "Business account created");
    }
}
