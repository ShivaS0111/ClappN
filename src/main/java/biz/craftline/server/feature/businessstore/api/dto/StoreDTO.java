package biz.craftline.server.feature.businessstore.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class StoreDTO {
    private Long id;

    private String storeName;
    private String countryCode;
    private String currencyCode;

    private String description;

    private int status;

    private Long businessType;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private BusinessDTO business;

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
    private java.util.Map<String, Integer> capabilityOverrides;
    private String email;
    private String phone;
    private String manager;
    private String hours;

    private String bannerUrl;

    private String galleryUrls;

    /** Null = not configured; true/false overrides business / global default for this store. */
    private Boolean acceptLowerClientDiscount;

    private Boolean customerMayChooseEmployee;

    private Integer customerCancelHours;

    @Builder.Default
    private Set<StoreOfferedServiceDTO> services = new HashSet<>();

    @Builder.Default
    private Set<StoreOfferedProductDTO> products = new HashSet<>();
}
