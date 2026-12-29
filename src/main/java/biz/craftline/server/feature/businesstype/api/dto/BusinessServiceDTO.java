package biz.craftline.server.feature.businesstype.api.dto;

import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;
import biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;


@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class BusinessServiceDTO {
    private Long id;

    private String name;

    private String desc;

    private List<String> searchNames;

    private Integer status;

    private Long businessId;

    private BusinessTypeDTO businessType;

    private List<BusinessTypeDTO> businessTypes;
    private List<Brand> brands;

    /** Optional business default price; omit/null if unset. Store may override. */
    private Float amount;

    /** Optional maximum retail price. */
    private Float mrp;

    /** Minimum service cost used as the package analog of product purchase cost. */
    private Float minCost;
    private String visitLocation;
    private ServiceCoverage coverage;

    private GstDefaults gstDefaults;
    private String sacCode;
    private String taxClassification;

    private Long currency;

    private List<CategoryDTO> categories;
    private Long duration;//in minutes

    private String thumbnailUrl;

    private String galleryUrls;

}
