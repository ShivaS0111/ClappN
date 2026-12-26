package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

@Data
public class CustomerLoginDTO {
    private Long userId;
    private Long customerId;
    private Long seatId;
    private String email;
}
