package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.feature.businessstore.api.dto.PublicBusinessSignupResponse;
import biz.craftline.server.feature.businessstore.api.dto.PublicBusinessTypeResponse;
import biz.craftline.server.feature.businessstore.api.request.PublicBusinessSignupRequest;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.businesstype.domain.service.BusinessTypeService;
import biz.craftline.server.feature.employeemanagement.domain.service.EmployeeService;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class PublicBusinessSignupService {

    private final BusinessEntityJpaRepository businesses;
    private final UserService userService;
    private final EmployeeService employeeService;
    private final BusinessTypeService businessTypeService;
    private final AccountMailService accountMailService;

    @Value("${app.frontend.login-url:http://localhost:5173/}")
    private String loginUrl;

    public List<PublicBusinessTypeResponse> listBusinessTypes() {
        return businessTypeService.findAll().stream()
                .map(type -> PublicBusinessTypeResponse.builder()
                        .id(type.getId())
                        .name(type.getBusinessName())
                        .description(type.getDescription())
                        .build())
                .toList();
    }

    @Transactional
    public PublicBusinessSignupResponse signup(PublicBusinessSignupRequest request) {
        String email = request.getOwnerEmail().trim().toLowerCase();
        if (userService.getUserByEmail(email).isPresent()) {
            throw new IllegalArgumentException("An account with this email already exists. Sign in instead.");
        }

        String description = request.getDescription();
        if ((description == null || description.isBlank()) && request.getBusinessType() != null
                && !request.getBusinessType().isBlank()) {
            description = request.getBusinessType().trim();
        }

        BusinessEntity business = BusinessEntity.builder()
                .businessName(request.getBusinessName().trim())
                .description(description)
                .contact(blankToNull(request.getContact()) != null ? request.getContact().trim() : request.getOwnerPhone().trim())
                .email(email)
                .address(blankToNull(request.getAddress()))
                .status(1)
                .galleryUrls("[]")
                .build();
        BusinessEntity savedBusiness = businesses.save(business);

        User owner = new User();
        owner.setFullName(request.getOwnerName().trim());
        owner.setEmail(email);
        owner.setPassword(request.getOwnerPassword());
        owner.setEnabled(true);
        owner.setVerified(1);
        owner.setAccountNonExpired(true);
        owner.setAccountNonLocked(true);
        owner.setCredentialsNonExpired(true);
        User savedOwner = userService.createUserWithHashedPassword(owner);

        savedBusiness.setCreatedBy(savedOwner.getId());
        businesses.save(savedBusiness);

        employeeService.grantOwnerMembership(
                savedOwner.getId(),
                savedBusiness.getId(),
                request.getOwnerName().trim(),
                email,
                request.getOwnerPhone().trim());

        accountMailService.afterCommit(() ->
                accountMailService.sendAccountCreated(savedOwner.getEmail(), savedOwner.getFullName()));

        return PublicBusinessSignupResponse.builder()
                .businessId(savedBusiness.getId())
                .businessName(savedBusiness.getBusinessName())
                .ownerEmail(email)
                .loginUrl(loginUrl)
                .build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
