package biz.craftline.server.feature.businesstype.infra.entity;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;

import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Date;
import java.util.ArrayList;
import java.util.List;


@Data
@Entity(name = "business_product")
public class BusinessProductEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false)
    private Long id;

    @Column(name = "name", nullable = false)
    private String name;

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
    @JoinColumn(name = "business_type", referencedColumnName = "id")
    private BusinessTypeEntity businessType;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "business_product_business_types",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "business_type_id")
    )
    private List<BusinessTypeEntity> businessTypes = new ArrayList<>();

    @ManyToOne
    @JoinColumn(name = "brand", referencedColumnName = "id")
    private BrandEntity brand;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "business_product_brands",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "brand_id")
    )
    private List<BrandEntity> brands = new ArrayList<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "business_product_categories",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "category_id")
    )
    private List<CategoryEntity> categories = new ArrayList<>();

    /** Optional business default sell price; store may override via store_item_price. Null = unset. */
    private Float amount;

    /** Optional maximum retail price used with the selling price to show a discount percent. */
    private Float mrp;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "gst_defaults", columnDefinition = "json")
    private GstDefaults gstDefaults;

    @Column(name = "hsn_code", length = 8)
    private String hsnCode;

    @Column(name = "tax_classification", length = 16)
    private String taxClassification;

    private Long currency;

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

