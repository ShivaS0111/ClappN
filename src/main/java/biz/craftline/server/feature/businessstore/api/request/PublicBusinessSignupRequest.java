package biz.craftline.server.feature.businessstore.api.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PublicBusinessSignupRequest {

    @NotBlank(message = "Business name is required")
    @Size(min = 2, max = 100, message = "Business name must be between 2 and 100 characters")
    private String businessName;

    @Size(max = 255, message = "Description must be at most 255 characters")
    private String description;

    @Size(max = 80, message = "Business type must be at most 80 characters")
    private String businessType;

    @Size(max = 40, message = "Contact must be at most 40 characters")
    private String contact;

    @Size(max = 255, message = "Address must be at most 255 characters")
    private String address;

    @NotBlank(message = "Owner name is required")
    @Size(min = 2, max = 100, message = "Owner name must be between 2 and 100 characters")
    private String ownerName;

    @NotBlank(message = "Owner email is required")
    @Email(message = "Owner email must be valid")
    @Size(max = 100, message = "Owner email must be at most 100 characters")
    private String ownerEmail;

    @NotBlank(message = "Owner phone is required")
    @Size(min = 7, max = 20, message = "Owner phone must be between 7 and 20 characters")
    private String ownerPhone;

    @NotBlank(message = "Owner password is required")
    @Size(min = 8, max = 100, message = "Owner password must be between 8 and 100 characters")
    private String ownerPassword;
}
