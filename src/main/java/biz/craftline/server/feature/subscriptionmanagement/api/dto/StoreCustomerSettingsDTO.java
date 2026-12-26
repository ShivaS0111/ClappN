package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

@Data
public class StoreCustomerSettingsDTO {
    private Long storeId;
    private Boolean customerMayChooseEmployee;
    private Integer customerCancelHours;
}
