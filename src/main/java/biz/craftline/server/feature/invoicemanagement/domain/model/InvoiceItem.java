package biz.craftline.server.feature.invoicemanagement.domain.model;


import lombok.*;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceItem {
    private Long productId;
    private Long itemType;
    private String itemName;
    private java.util.List<biz.craftline.server.feature.ordermanagement.domain.model.PackageContent> packageContents;
    private int quantity;
    private BigDecimal unitPrice;
    private String gstMode;
    private BigDecimal gstRate;
    private BigDecimal cgstRate;
    private BigDecimal sgstRate;
    private BigDecimal gstAmount;
    private BigDecimal discountAmount;
    private String hsnSac;

    private java.math.BigDecimal billDiscountShare;
}
