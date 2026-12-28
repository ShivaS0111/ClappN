package biz.craftline.server.feature.businessstore.domain.model;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
@EqualsAndHashCode
public class StoreOfferedService {

    private Long id;

    private String aliasName;

    private String description;
    private Long storeId;
    private Long businessId;

    private int status;

    private Long businessServiceId;
    private String visitLocation;
    private biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage coverage;
    private GstDefaults gstDefaults;
    private Double mrp;
    private Double minCost;

    private Long createdBy;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private String thumbnailUrl;

    private String galleryUrls;

    private StoreItemPrice price;
}
