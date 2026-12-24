package biz.craftline.server.feature.businessstore.domain.model;

import lombok.*;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@EqualsAndHashCode
public class Business {

    private Long id;

    private String businessName;

    private String description;
    private String contact;
    private String email;
    private String website;
    private String address;
    private Double latitude;
    private Double longitude;
    private Long createdBy;

    private Integer status;

    private String bannerUrl;

    private String galleryUrls;

    /** Null = not configured at business level. */
    private Boolean acceptLowerClientDiscount;

    private String gstin;
    private String taxpayerType;
    private String gstStateCode;
    private String enrolmentNumber;
    private String pan;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private Set<Store> stores = new HashSet<>();

}
