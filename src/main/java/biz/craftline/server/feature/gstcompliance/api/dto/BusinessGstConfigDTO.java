package biz.craftline.server.feature.gstcompliance.api.dto;

import lombok.Data;

@Data
public class BusinessGstConfigDTO {
    private Long businessId;
    private String businessName;
    private String gstin;
    private String taxpayerType;
    private String gstStateCode;
    private String enrolmentNumber;
    private String pan;
    private String storeStateCode;
    private Long storeId;
}
