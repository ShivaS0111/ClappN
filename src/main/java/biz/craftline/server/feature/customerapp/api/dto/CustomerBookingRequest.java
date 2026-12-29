package biz.craftline.server.feature.customerapp.api.dto;

import lombok.Data;

import java.util.List;

@Data
public class CustomerBookingRequest {
    private Long storeId;
    private Long subscriptionSeatId;
    private Long previousBookingId;
    private List<Long> serviceIds;
    private List<Long> addOnIds;
    private String appointmentDate;
    private String appointmentTime;
    private String locationType;
    private String address;
    private Long staffId;
    private biz.craftline.server.feature.businesstype.domain.model.ServiceCoverage.Search search;
}
