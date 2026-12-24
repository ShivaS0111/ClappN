package biz.craftline.server.feature.invoicemanagement.infra.entity;


import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "invoice_item")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvoiceItemEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "invoice_id", nullable = false)
    private Long invoiceId;

    @Column(name = "product_id", nullable = false)
    private Long productId;
    private Long itemType;
    private String itemName;
    @Column(name = "package_contents", columnDefinition = "TEXT")
    private String packageContents;

    private int quantity;

    private BigDecimal unitPrice;
    private String gstMode;
    @Column(precision = 40, scale = 4)
    private BigDecimal gstRate;
    @Column(precision = 40, scale = 4)
    private BigDecimal cgstRate;
    @Column(precision = 40, scale = 4)
    private BigDecimal sgstRate;
    private BigDecimal gstAmount;
    private BigDecimal discountAmount;
    private String hsnSac;

    @jakarta.persistence.Column(name = "bill_discount_share", precision = 19, scale = 2)
    private java.math.BigDecimal billDiscountShare;
}
