package biz.craftline.server.feature.couponmanagement.api.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class PromotionPreviewRequest {
    private Long storeId;
    private Long businessId;
    private Long userId;
    private Long customerId;
    private String couponCode;
    private String manualBillDiscountType;
    private Double manualBillDiscountValue;
    private List<PreviewLine> items = new ArrayList<>();

    @Data
    public static class PreviewLine {
        private Long itemType;
        private Long itemId;
        private int quantity;
        private Double unitPrice;
        private String gstMode;
        private Double gstPercentage;
        private Double cgstPercentage;
        private Double sgstPercentage;
        private String manualDiscountType;
        private Double manualDiscountValue;
    }
}
