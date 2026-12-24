package biz.craftline.server.feature.couponmanagement.api.controller;

import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.couponmanagement.api.dto.PromotionPreviewRequest;
import biz.craftline.server.feature.couponmanagement.domain.service.PromotionService;
import biz.craftline.server.feature.ordermanagement.application.service.ManualCheckoutDiscounts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PromotionControllerManualPermissionTest {
    @Mock private PromotionService promotionService;
    @Mock private BusinessActionAuthorization businessAuthorization;
    @Mock private SecurityContextService securityContextService;
    @Mock private biz.craftline.server.feature.gstcompliance.application.GstComplianceService gstComplianceService;
    @InjectMocks private PromotionController controller;

    @Test
    void requiresPreviewPermissionInTargetBusinessBeforeEvaluatingManualDiscount() {
        PromotionPreviewRequest request = request();
        when(promotionService.resolveBusinessId(5L)).thenReturn(20L);
        doThrow(new AccessDeniedException("Target preview permission denied")).when(businessAuthorization)
                .requireAny(20L, "order.create", "coupon.read");

        assertThrows(AccessDeniedException.class, () -> controller.preview(request));
        verify(securityContextService).validateStoreAccess(5L);
        verify(businessAuthorization, never()).require(20L, ManualCheckoutDiscounts.PERMISSION);
        verify(promotionService, never()).preview(any());
    }

    @Test
    void requiresDedicatedPermissionInAdditionToTargetPreviewPermission() {
        PromotionPreviewRequest request = request();
        when(promotionService.resolveBusinessId(5L)).thenReturn(20L);
        doThrow(new AccessDeniedException("Target manual discount permission denied")).when(businessAuthorization)
                .require(20L, ManualCheckoutDiscounts.PERMISSION);

        assertThrows(AccessDeniedException.class, () -> controller.preview(request));
        verify(businessAuthorization).requireAny(20L, "order.create", "coupon.read");
        verify(promotionService, never()).preview(any());
    }

    private PromotionPreviewRequest request() {
        PromotionPreviewRequest request = new PromotionPreviewRequest();
        request.setStoreId(5L);
        request.setManualBillDiscountType("fixed");
        request.setManualBillDiscountValue(5.0);
        PromotionPreviewRequest.PreviewLine line = new PromotionPreviewRequest.PreviewLine();
        line.setItemId(1L);
        line.setItemType(1L);
        line.setQuantity(1);
        request.setItems(List.of(line));
        return request;
    }
}
