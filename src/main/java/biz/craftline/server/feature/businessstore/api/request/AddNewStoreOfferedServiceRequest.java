package biz.craftline.server.feature.businessstore.api.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class AddNewStoreOfferedServiceRequest {

    private String aliasName;

    private String description;

    private int status;

    private long businessServiceId;
    private String visitLocation;
    private biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage coverage;

    private long storeId;
    private Long businessId;

    private String thumbnailUrl;

    private String galleryUrls;

    private Double sellingPrice;

}
