package biz.craftline.server.feature.businesstype.infra.entity;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;

import jakarta.persistence.*;
import lombok.Data;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Date;
import java.util.ArrayList;
import java.util.List;


@Setter
@Getter
@Entity(name = "business_service")
public class BusinessServiceEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false)
    private Long id;

    @Column(name = "service_name", nullable = false)
    private String serviceName;

    @Column(name = "description")
    private String description;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "search_names", columnDefinition = "json")
    private List<String> searchNames;

    private int status;

    /** Owning tenant business; null = platform/shared template. */
    @Column(name = "business_id")
    private Long businessId;

    @ManyToOne
    @JoinColumn(name = "business_type", nullable = false)
    private BusinessTypeEntity businessType;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "business_service_business_types",
            joinColumns = @JoinColumn(name = "service_id"),
            inverseJoinColumns = @JoinColumn(name = "business_type_id")
    )
    private List<BusinessTypeEntity> businessTypes = new ArrayList<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "business_service_brands",
            joinColumns = @JoinColumn(name = "service_id"),
            inverseJoinColumns = @JoinColumn(name = "brand_id"))
    private List<BrandEntity> brands = new ArrayList<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "business_service_categories",
            joinColumns = @JoinColumn(name = "service_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id")
    )
    private List<CategoryEntity> categories = new ArrayList<>();

    /** Optional business default sell price; store may override via store_item_price. Null = unset. */
    private Float amount;

    /** Optional maximum retail price used with the selling price to show a discount percent. */
    private Float mrp;

    /** Minimum service cost. Package purchase totals treat this like a product purchase cost. */
    @Column(name = "min_cost")
    private Float minCost;

    @Column(name = "visit_location", length = 16)
    private String visitLocation = "STORE";

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "coverage", columnDefinition = "json")
    private biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage coverage;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "gst_defaults", columnDefinition = "json")
    private GstDefaults gstDefaults;

    @Column(name = "sac_code", length = 8)
    private String sacCode;

    @Column(name = "tax_classification", length = 16)
    private String taxClassification;

    private Long currency;
    private Long duration;//in minutes

    private Long createdBy;

    @Column(name = "thumbnail_url", length = 500)
    private String thumbnailUrl;

    @Column(name = "gallery_urls", columnDefinition = "JSON")
    private String galleryUrls;

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private Date createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Date updatedAt;

}

