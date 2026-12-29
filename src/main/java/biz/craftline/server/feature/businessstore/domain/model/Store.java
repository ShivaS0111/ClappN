package biz.craftline.server.feature.businessstore.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@EqualsAndHashCode
public class Store {
    private Long id;

    private String storeName;
    private String countryCode;

    private String description;

    private int status;

    private Long businessType;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private Business business;

    private Long addressId;

    private String address;
    private String area;
    private String city;
    private String state;
    private Double latitude;
    private Double longitude;
    private Boolean offerProducts;
    private Boolean offerServices;
    private Boolean offerPackages;
    /** Create or edit choices. A missing key or null value means configure later. */
    private java.util.Map<String, Integer> capabilities;
    /** Saved store overrides returned on read. */
    private java.util.Map<String, Integer> capabilityOverrides;

    private String email;
    private String phone;
    private String manager;
    private String hours;

    private String bannerUrl;

    private String galleryUrls;

    /** Null = not configured at store level (inherit business / default). */
    private Boolean acceptLowerClientDiscount;

    private Boolean customerMayChooseEmployee;

    private Integer customerCancelHours;

    @Builder.Default
    private Set<StoreOfferedService> services = new HashSet<>();

    @Builder.Default
    private Set<StoreOfferedProduct> products = new HashSet<>();
}
