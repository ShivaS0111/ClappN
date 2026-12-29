package biz.craftline.server.feature.businessstore.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AddNewStoreRequest {

    @NotNull(message = "Store name is required")
    @Size(min = 2, max = 100, message = "Store name must be between 2 and 100 characters")
    private String storeName;
    private String countryCode;

    @Size(max = 255, message = "Description must be at most 255 characters")
    private String description;

    private int status;

    private long businessType;

    @NotNull(message = "Business ID is required")
    private Long businessId;

    private long addressId;

    private String address;
    private String area;
    private String city;
    private String state;
    private Double latitude;
    private Double longitude;
    private Boolean offerProducts;
    private Boolean offerServices;
    private Boolean offerPackages;
    /** Optional capability values. Omit a key, or send null, to configure it later. */
    private Map<String, Integer> capabilities;
    private String email;
    private String phone;
    private String hours;

    private String bannerUrl;

    private String galleryUrls;

}
