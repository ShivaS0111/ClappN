package biz.craftline.server.feature.businessstore.infra.entity;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.HashSet;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@Entity(name = "business")
public class BusinessEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(nullable = false)
    private Long id;

    @Column(name = "business_name")
    private String businessName;

    @Column(name = "description")
    private String description;

    private int status;

    private String contact;
    private String email;
    private String website;
    private String address;
    private Double latitude;
    private Double longitude;

    private Long createdBy;

    @Column(name = "banner_url", length = 500)
    private String bannerUrl;

    @Column(name = "gallery_urls", columnDefinition = "JSON")
    private String galleryUrls;

    /**
     * When non-null, controls accepting lower-than-entitled client discounts on place-order.
     * Null = not configured (inherit global default).
     */
    @Column(name = "accept_lower_client_discount")
    private Boolean acceptLowerClientDiscount;

    @Column(name = "gstin", length = 15)
    private String gstin;

    @Column(name = "taxpayer_type", length = 20)
    private String taxpayerType;

    @Column(name = "gst_state_code", length = 2)
    private String gstStateCode;

    @Column(name = "enrolment_number", length = 32)
    private String enrolmentNumber;

    @Column(length = 10)
    private String pan;

    @CreationTimestamp
    @Column(updatable = false, name = "created_at")
    private Timestamp createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Timestamp updatedAt;

    @OneToMany(mappedBy = "business")
    @JsonManagedReference
    private Set<StoreEntity> stores = new HashSet<>();

}