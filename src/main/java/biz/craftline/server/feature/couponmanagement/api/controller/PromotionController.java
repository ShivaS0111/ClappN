package biz.craftline.server.feature.couponmanagement.api.controller;

import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.feature.ordermanagement.application.service.ManualCheckoutDiscounts;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionPreviewRequest;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionPreviewResponse;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionRequest;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionResponse;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionUsageResponse;
import biz.craftline.server.feature.couponmanagement.api.mapper.PromotionMapper;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionApplyResult;
import biz.craftline.server.feature.couponmanagement.application.service.PromotionOrderContext;
import biz.craftline.server.feature.couponmanagement.domain.model.Promotion;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.util.APIResponse;
import biz.craftline.server.feature.ordermanagement.application.service.CheckoutGst;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/promotions")
@RequiredArgsConstructor
public class PromotionController {

    private final PromotionService promotionService;
    private final BusinessActionAuthorization businessAuthorization;
    private final SecurityContextService securityContextService;
    private final biz.craftline.server.feature.gstcompliance.application.GstComplianceService gstComplianceService;

    @GetMapping("/business/{businessId}")
    @RequirePermission("coupon.read")
    public ResponseEntity<APIResponse<List<PromotionResponse>>> byBusiness(@PathVariable Long businessId) {
        List<PromotionResponse> list = promotionService.listByBusiness(businessId).stream()
                .map(PromotionMapper::toResponse)
                .toList();
        return APIResponse.ok(list);
    }

    @GetMapping("/store/{storeId}")
    @RequirePermission("coupon.read")
    public ResponseEntity<APIResponse<List<PromotionResponse>>> byStore(@PathVariable Long storeId) {
        List<PromotionResponse> list = promotionService.listByStore(storeId).stream()
                .map(PromotionMapper::toResponse)
                .toList();
        return APIResponse.ok(list);
    }

    @GetMapping("/{id}")
    @RequirePermission("coupon.read")
    public ResponseEntity<APIResponse<PromotionResponse>> get(@PathVariable Long id) {
        try {
            return APIResponse.ok(PromotionMapper.toResponse(promotionService.getById(id)));
        } catch (EntityNotFoundException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @GetMapping("/{id}/usage")
    @RequirePermission("coupon.read")
    public ResponseEntity<APIResponse<PromotionUsageResponse>> usage(@PathVariable Long id) {
        try {
            return APIResponse.ok(PromotionMapper.toUsage(promotionService.getById(id)));
        } catch (EntityNotFoundException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.NOT_FOUND);
        }
    }

    @PostMapping
    @RequirePermission("coupon.create")
    public ResponseEntity<APIResponse<PromotionResponse>> create(@RequestBody PromotionRequest request) {
        try {
            Promotion created = promotionService.create(PromotionMapper.toDomain(request));
            return APIResponse.ok(PromotionMapper.toResponse(created));
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }

    @PutMapping("/{id}")
    @RequirePermission("coupon.update")
    public ResponseEntity<APIResponse<PromotionResponse>> update(
            @PathVariable Long id, @RequestBody PromotionRequest request) {
        try {
            Promotion updated = promotionService.update(id, PromotionMapper.toDomain(request));
            return APIResponse.ok(PromotionMapper.toResponse(updated));
        } catch (EntityNotFoundException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }

    @PostMapping("/{id}/activate")
    @RequirePermission("coupon.update")
    public ResponseEntity<APIResponse<PromotionResponse>> activate(@PathVariable Long id) {
        return setStatus(id, "ACTIVE");
    }

    @PostMapping("/{id}/pause")
    @RequirePermission("coupon.update")
    public ResponseEntity<APIResponse<PromotionResponse>> pause(@PathVariable Long id) {
        return setStatus(id, "PAUSED");
    }

    @PostMapping("/preview")
    public ResponseEntity<APIResponse<PromotionPreviewResponse>> preview(@RequestBody PromotionPreviewRequest request) {
        try {
            if (request.getStoreId() == null) {
                return APIResponse.badRequest("storeId is required");
            }
            if (request.getItems() == null || request.getItems().isEmpty()) {
                return APIResponse.badRequest("items are required");
            }
            List<PromotionOrderContext.Line> lines = new ArrayList<>();
            for (PromotionPreviewRequest.PreviewLine item : request.getItems()) {
                if (item.getItemId() == null || item.getQuantity() <= 0) {
                    return APIResponse.badRequest("each item needs an itemId and positive quantity");
                }
                lines.add(PromotionOrderContext.Line.builder()
                        .itemType(item.getItemType())
                        .itemId(item.getItemId())
                        .quantity(item.getQuantity())
                        .discountAmount(BigDecimal.ZERO)
                        .build());
            }
            PromotionOrderContext ctx = PromotionOrderContext.builder()
                    .storeId(request.getStoreId())
                    .customerId(request.getCustomerId() != null && securityContextService.isStaff()
                            && securityContextService.hasPermission("customer.read") ? request.getCustomerId() : null)
                    .couponCode(request.getCouponCode())
                    .lines(lines)
                    .build();
            var manualLineClaims = request.getItems().stream()
                    .map(item -> new ManualCheckoutDiscounts.Claim(item.getManualDiscountType(), item.getManualDiscountValue()))
                    .toList();
            var manualBillClaim = new ManualCheckoutDiscounts.Claim(request.getManualBillDiscountType(),
                    request.getManualBillDiscountValue());
            boolean hasManual = ManualCheckoutDiscounts.supplied(manualLineClaims, manualBillClaim);
            if (hasManual) {
                securityContextService.validateStoreAccess(request.getStoreId());
                Long targetBusinessId = promotionService.resolveBusinessId(request.getStoreId());
                businessAuthorization.requireAny(targetBusinessId, "order.create", "coupon.read");
                businessAuthorization.require(targetBusinessId, ManualCheckoutDiscounts.PERMISSION);
            }
            PromotionApplyResult result = promotionService.preview(ctx);
            ManualCheckoutDiscounts.Result manual = null;
            if (hasManual) {
                var gross = lines.stream().map(line ->
                        line.getUnitPrice().multiply(BigDecimal.valueOf(line.getQuantity()))).toList();
                manual = ManualCheckoutDiscounts.calculate(gross, result, manualLineClaims, manualBillClaim);
            }
            gstComplianceService.normalizePreview(request.getStoreId(), request.getItems());
            return APIResponse.ok(toPreviewResponse(result, lines, request.getItems(), manual, manualBillClaim));
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }

    private ResponseEntity<APIResponse<PromotionResponse>> setStatus(Long id, String status) {
        try {
            return APIResponse.ok(PromotionMapper.toResponse(promotionService.setStatus(id, status)));
        } catch (EntityNotFoundException e) {
            return APIResponse.error(e.getMessage(), HttpStatus.NOT_FOUND);
        } catch (IllegalArgumentException e) {
            return APIResponse.badRequest(e.getMessage());
        }
    }

    private static PromotionPreviewResponse toPreviewResponse(
            PromotionApplyResult result, List<PromotionOrderContext.Line> lines,
            List<PromotionPreviewRequest.PreviewLine> inputs, ManualCheckoutDiscounts.Result manual,
            ManualCheckoutDiscounts.Claim manualBillClaim) {
        var gstLines = new ArrayList<CheckoutGst.Line>();
        var discounts = new ArrayList<BigDecimal>();
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            var input = inputs.get(i);
            gstLines.add(new CheckoutGst.Line((line.getUnitPrice() == null ? BigDecimal.ZERO : line.getUnitPrice()).multiply(BigDecimal.valueOf(line.getQuantity())),
                    input.getGstPercentage(), input.getGstMode(), input.getCgstPercentage(), input.getSgstPercentage()));
            discounts.add(result.getLineDiscounts() != null && i < result.getLineDiscounts().size() ? result.getLineDiscounts().get(i) : BigDecimal.ZERO);
        }
        var gst = manual == null
                ? CheckoutGst.calculate(gstLines, discounts, result.getBillDiscount())
                : ManualCheckoutDiscounts.calculateGst(gstLines, manual);
        PromotionPreviewResponse resp = new PromotionPreviewResponse();
        resp.setSubtotal(manual == null ? result.getSubtotal() : manual.subtotal());
        resp.setTotalDiscount(manual == null ? result.getTotalDiscount() : manual.totalDiscount());
        resp.setBillDiscount(manual == null ? result.getBillDiscount() : manual.billDiscount());
        resp.setBillDiscountType(manual != null && manual.manualBill().signum() > 0
                ? manualBillClaim.snapshotType() : result.getBillDiscountType());
        if (manual != null) resp.setManualBillDiscount(manual.manualBill());
        resp.setCouponCode(result.getCouponCode());
        resp.setTotalGst(gst.total());
        resp.setGstExtra(gst.extra());
        resp.setPayable((manual == null ? result.getPayable() : manual.payable()).add(gst.extra()));
        resp.setAppliedPromotionIds(result.getAppliedPromotionIds());
        List<PromotionPreviewResponse.LineDiscount> lineDiscounts = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            PromotionPreviewResponse.LineDiscount ld = new PromotionPreviewResponse.LineDiscount();
            ld.setItemId(lines.get(i).getItemId());
            ld.setItemType(lines.get(i).getItemType());
            ld.setUnitPrice(lines.get(i).getUnitPrice());
            ld.setDiscountAmount(manual == null ? discounts.get(i) : manual.lineDiscounts().get(i));
            if (manual != null) ld.setManualDiscountAmount(manual.manualLines().get(i));
            ld.setGstAmount(gst.lineAmounts().get(i));
            lineDiscounts.add(ld);
        }
        resp.setLineDiscounts(lineDiscounts);
        return resp;
    }
}
