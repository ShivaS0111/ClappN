package biz.craftline.server.feature.businessstore.infra.entity;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Timestamp;
import java.util.HashSet;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@Entity
@Table(name = "store")
public class StoreEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false)
    private Long id;

    @Column(name = "store_name")
    private String storeName;
    @Column(name = "country_code", length = 2)
    private String countryCode;

    @Column(name = "description")
    private String description;

    private int status;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "business_type")
    private Long businessType;

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private Timestamp createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Timestamp updatedAt;

    @ManyToOne
    @JoinColumn(name = "business_id", referencedColumnName = "id")
    @JsonBackReference
    private BusinessEntity business;

    @Column(name = "address_id")
    private Long addressId;

    private String address;
    @Column(name = "area", length = 120)
    private String area;
    @Column(name = "city", length = 120)
    private String city;
    @Column(name = "state", length = 120)
    private String state;
    private Double latitude;
    private Double longitude;
    @Column(name = "offer_products")
    private Boolean offerProducts;
    @Column(name = "offer_services")
    private Boolean offerServices;
    @Column(name = "offer_packages")
    private Boolean offerPackages;
    private String email;
    private String phone;
    private String manager;
    private String hours;

    @Column(name = "banner_url", length = 500)
    private String bannerUrl;

    @Column(name = "gallery_urls", columnDefinition = "JSON")
    private String galleryUrls;

    /**
     * When non-null, store-level override for accepting lower-than-entitled client discounts.
     * Null = not configured (inherit business, then global default).
     */
    @Column(name = "accept_lower_client_discount")
    private Boolean acceptLowerClientDiscount;

    @Column(name = "gst_state_code", length = 2)
    private String gstStateCode;

    @Column(name = "customer_may_choose_employee", nullable = false)
    private Boolean customerMayChooseEmployee = false;

    @Column(name = "customer_cancel_hours", nullable = false)
    private Integer customerCancelHours = 2;

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "store_services",
            joinColumns = @JoinColumn(name = "store_id"),
            inverseJoinColumns = @JoinColumn(name = "store_service_id"))
    @JsonManagedReference("store-service")
    private Set<StoreOfferedServiceEntity> services = new HashSet<>();

    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "store_products",
            joinColumns = @JoinColumn(name = "store_id"),
            inverseJoinColumns = @JoinColumn(name = "store_product_id"))
    @JsonManagedReference("store-product")
    private Set<StoreOfferedProductEntity> products = new HashSet<>();
}