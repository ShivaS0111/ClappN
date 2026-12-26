package biz.craftline.server.feature.subscriptionmanagement.api.dto;

import lombok.Data;

@Data
public class CreateCustomerLoginRequest {
    private String email;
    private String password;
}
