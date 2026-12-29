package biz.craftline.server.feature.businessstore.infra.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "store_offered_package")
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StoreOfferedPackageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String description;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "search_names", columnDefinition = "json")
    private List<String> searchNames;

    @Column(name = "store_id", nullable = false)
    private Long storeId;

    private Integer status;

    private Double price;

    private Boolean available;

    @Column(name = "expires_at")
    private LocalDate expiresAt;

    @Column(name = "suggested_price")
    private Double suggestedPrice;

    @Column(name = "purchase_cost")
    private Double purchaseCost;

    @Column(name = "total_mrp")
    private Double totalMrp;

    @Column(name = "total_selling_price")
    private Double totalSellingPrice;

    @Column(name = "price_review_required", nullable = false)
    @Builder.Default
    private boolean priceReviewRequired = false;

    @Column(name = "price_notice", length = 500)
    private String priceNotice;

    @Column(name = "show_as_product", nullable = false)
    @Builder.Default
    private boolean showAsProduct = false;

    @Column(name = "show_as_service", nullable = false)
    @Builder.Default
    private boolean showAsService = false;

    @Column(name = "show_as_package", nullable = false)
    @Builder.Default
    private boolean showAsPackage = true;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @JoinColumn(name = "package_id", nullable = false)
    @Builder.Default
    private List<StoreOfferedPackageItemEntity> items = new ArrayList<>();

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private Timestamp createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Timestamp updatedAt;
}
