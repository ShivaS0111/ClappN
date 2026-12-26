package biz.craftline.server.feature.customerapp.api.dto;

import lombok.Data;

@Data
public class CustomerRescheduleRequest {
    private String appointmentDate;
    private String appointmentTime;
    private String locationType;
    private String address;
    private Long staffId;
}
