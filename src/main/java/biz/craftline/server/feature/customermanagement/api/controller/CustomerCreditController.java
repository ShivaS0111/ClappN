package biz.craftline.server.feature.customermanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.feature.customermanagement.api.dto.CreditRepaymentRequest;
import biz.craftline.server.feature.customermanagement.api.dto.CustomerCreditDTO;
import biz.craftline.server.feature.customermanagement.application.service.CustomerCreditService;
import biz.craftline.server.util.APIResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/customers")
@RequiredArgsConstructor
public class CustomerCreditController {
    private final CustomerCreditService credit;

    @GetMapping("/{id}/credit")
    @RequirePermission("customer.read")
    public ResponseEntity<APIResponse<CustomerCreditDTO>> credit(@PathVariable Long id) {
        return APIResponse.success(credit.overview(id), "Customer credit retrieved");
    }

    @PostMapping("/{id}/credit-repayments")
    @RequirePermission("payment.create")
    public ResponseEntity<APIResponse<CustomerCreditDTO>> repay(
            @PathVariable Long id, @Valid @RequestBody CreditRepaymentRequest request) {
        return APIResponse.success(credit.repay(id, request.amountMinor()), "Credit repayment recorded");
    }
}
