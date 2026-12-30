package biz.craftline.server.feature.businessstore.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PublicBusinessSignupResponse {
    private Long businessId;
    private String businessName;
    private String ownerEmail;
    private String loginUrl;
}
