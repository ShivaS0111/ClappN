package biz.craftline.server.feature.businessstore.application.service;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.config.security.BusinessActionAuthorization;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.businessstore.domain.model.Business;
import biz.craftline.server.feature.businessstore.domain.service.BusinessEntityService;
import biz.craftline.server.feature.businessstore.infra.entity.BusinessEntity;
import biz.craftline.server.feature.businessstore.infra.mapper.BusinessEntityMapper;
import biz.craftline.server.feature.businessstore.infra.repository.BusinessEntityJpaRepository;
import biz.craftline.server.feature.employeemanagement.domain.model.Employee;
import biz.craftline.server.feature.employeemanagement.domain.service.EmployeeService;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.RoleService;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@AllArgsConstructor
@Repository
public class BusinessEntityServiceImpl implements BusinessEntityService {

    private static final Logger log = LoggerFactory.getLogger(BusinessEntityServiceImpl.class);
    @Autowired
    BusinessEntityMapper mapper;

    @Autowired
    BusinessEntityJpaRepository businessEntityRepository;

    @Autowired
    SecurityContextService securityContextService;

    @Autowired
    private BusinessActionAuthorization businessAuthorization;

    @Autowired
    private UserService userService;
    @Autowired
    private EmployeeService employeeService;
    @Autowired
    private RoleService roleService;
    @Autowired
    private AccountMailService accountMailService;

    @Override
    public List<Business> findAll() {
        List<Long> accessibleBusinessIds = securityContextService.getAccessibleBusinessIds();
        if (accessibleBusinessIds == null) {
            // SYSTEM_ADMIN — unrestricted
            return businessEntityRepository.findAll().stream().map(mapper::toDomain).collect(Collectors.toList());
        }
        if (accessibleBusinessIds.isEmpty()) {
            return List.of();
        }
        return businessEntityRepository.findAllById(accessibleBusinessIds).stream()
                .map(mapper::toDomain).collect(Collectors.toList());
    }

    @Override
    public void deleteBusinessTypeById(Long id) {
        securityContextService.validateBusinessAccess(id);
        businessAuthorization.require(id, "business.delete");
        businessEntityRepository.deleteBusinessTypeById(id);
    }

    @Override
    public Optional<Business> findById(Long id) {
        securityContextService.validateBusinessAccess(id);
        return businessEntityRepository.findById(id).map(businessEntity -> mapper.toDomain(businessEntity));
    }

    @Override
    public Business save(Business business) {
        Long businessId = business.getId();
        if (businessId == null) {
            businessAuthorization.requirePlatformAdmin();
        } else {
            securityContextService.validateBusinessAccess(businessId);
            businessAuthorization.require(businessId, "business.update");
        }
        BusinessEntity entity = mapper.toEntity(business);
        return mapper.toDomain(businessEntityRepository.save(entity));
    }

    @Override
    public List<Business> search(String keyword) {
        String q = keyword == null ? "" : keyword.trim().toLowerCase();
        List<Business> results = businessEntityRepository.findByNameContaining(q)
                .stream().map(mapper::toDomain).collect(Collectors.toList());
        List<Long> accessibleBusinessIds = securityContextService.getAccessibleBusinessIds();
        if (accessibleBusinessIds == null) {
            return results; // SYSTEM_ADMIN
        }
        return results.stream()
                .filter(b -> accessibleBusinessIds.contains(b.getId()))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public Business createBusinessWithOwner(Business business, String ownerName, String ownerEmail, String ownerPhone, String ownerPassword) {
        if (business.getId() != null) {
            throw new IllegalArgumentException("A new business cannot have an ID");
        }
        // Save business
        Business savedBusiness = save(business);

        // Check if user already exists
        Optional<User> existingUser = userService.getUserByEmail(ownerEmail);

        User savedOwner;
        if(existingUser.isPresent()) {
            log.info("Using existing owner account for business {}", savedBusiness.getId());
            savedOwner = existingUser.get();
        }else {
            User ownerUser = new User();
            ownerUser.setFullName(ownerName);
            ownerUser.setEmail(ownerEmail);
            ownerUser.setPassword(ownerPassword);
            ownerUser.setEnabled(true);
            // Owner should be verified by server-side business creation flow
            ownerUser.setVerified(1);
            ownerUser.setAccountNonExpired(true);
            ownerUser.setAccountNonLocked(true);
            ownerUser.setCredentialsNonExpired(true);
            savedOwner = userService.createUserWithHashedPassword(ownerUser);
            String createdEmail = savedOwner.getEmail();
            String createdName = savedOwner.getFullName();
            accountMailService.afterCommit(() -> accountMailService.sendAccountCreated(createdEmail, createdName));
        }

        Long ownerRoleId = roleService.getRoleByName("BUSINESS_OWNER")
                .orElseThrow(() -> new RuntimeException("BUSINESS_OWNER role not found")).getId();

        // Grant ownership through the business membership.
        Employee ownerEmployee = new Employee();
        ownerEmployee.setUserId(savedOwner.getId());
        ownerEmployee.setRoleId(ownerRoleId);
        ownerEmployee.setBusinessId(savedBusiness.getId());
        ownerEmployee.setName(ownerName);
        ownerEmployee.setEmail(ownerEmail);
        ownerEmployee.setPhone(ownerPhone);
        ownerEmployee.setEmployeeCode("OWNER-" + savedBusiness.getId());
        employeeService.createEmployee(ownerEmployee);

        return savedBusiness;
    }
}
