package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

@Data
public class SubscriptionPackageServiceDTO {
    private Long storeServiceId;
    private String serviceName;
    private Boolean unlimited;
    private Integer visitQuota;
}
