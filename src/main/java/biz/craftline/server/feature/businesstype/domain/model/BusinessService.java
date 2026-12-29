package biz.craftline.server.feature.businesstype.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class BusinessService {
    private Long id;
    private String serviceName;
    private String description;
    private List<String> searchNames;
    private Integer status;
    /** Owning tenant business; null = platform/shared template. */
    private Long businessId;
    private BusinessType businessType;
    private List<BusinessType> businessTypes;
    private List<Brand> brands;
    private Float amount;
    private Float mrp;
    private Float minCost;
    private String visitLocation;
    private ServiceCoverage coverage;

    private GstDefaults gstDefaults;
    private String sacCode;
    private String taxClassification;
    private Long currency;
    private List<Category> categories;
    private Long duration;//in minutes
    private String thumbnailUrl;
    private String galleryUrls;
}
