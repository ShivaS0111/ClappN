package biz.craftline.server.feature.businesstype.api.dto;

import biz.craftline.server.feature.businesstype.domain.model.GstDefaults;


import biz.craftline.server.feature.businesstype.domain.model.Brand;
import biz.craftline.server.feature.businesstype.domain.model.Category;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;


@NoArgsConstructor
@AllArgsConstructor
@Data
@Builder
public class BusinessProductDTO {
    private Long id;

    private String name;

    private String desc;

    private List<String> searchNames;

    private int status;

    private Long businessId;

    private BusinessTypeDTO businessType;

    private List<BusinessTypeDTO> businessTypes;

    private List<Category> categories;

    /** Optional business default price; omit/null if unset. Store may override. */
    private Float amount;

    /** Optional maximum retail price. */
    private Float mrp;

    private GstDefaults gstDefaults;
    private String hsnCode;
    private String taxClassification;

    private Long currency;

    private Brand brand;

    private List<Brand> brands;

    private String thumbnailUrl;

    private String galleryUrls;

}
