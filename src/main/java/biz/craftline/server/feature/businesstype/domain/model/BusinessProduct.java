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
public class BusinessProduct {
    private Long id;
    private String name;
    private String description;
    private List<String> searchNames;
    private int status;
    /** Owning tenant business; null = platform/shared template. */
    private Long businessId;
    private BusinessType businessType;
    private List<BusinessType> businessTypes;
    private List<Category> categories;
    private Float amount;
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
