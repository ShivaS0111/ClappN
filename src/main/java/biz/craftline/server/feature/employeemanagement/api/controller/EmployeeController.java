package biz.craftline.server.feature.employeemanagement.api.controller;

import biz.craftline.server.config.mail.AccountMailService;
import biz.craftline.server.config.security.RequirePermission;
import biz.craftline.server.config.security.SecurityContextService;
import biz.craftline.server.feature.employeemanagement.api.dto.EmployeeRequest;
import biz.craftline.server.feature.employeemanagement.api.dto.EmployeeResponse;
import biz.craftline.server.feature.employeemanagement.api.mapper.EmployeeMapper;
import biz.craftline.server.feature.employeemanagement.domain.model.Employee;
import biz.craftline.server.feature.employeemanagement.domain.service.EmployeeService;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.domain.service.PasswordResetService;
import biz.craftline.server.feature.usermanagement.domain.service.UserService;
import biz.craftline.server.util.APIResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@RestController
@RequestMapping("/api/employees")
public class EmployeeController {
    @Autowired
    private EmployeeService employeeService;

    @Autowired
    private SecurityContextService securityContextService;

    @Autowired
    private UserService userService;

    @Autowired
    private AccountMailService accountMailService;

    @Autowired
    private PasswordResetService passwordResetService;

    @GetMapping
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<List<EmployeeResponse>>> getAllEmployees() {
        List<Long> accessibleStores = securityContextService.getAccessibleStoreIds();
        List<EmployeeResponse> list = employeeService.getAllEmployees()
                .stream()
                .map(employee -> EmployeeMapper.toScopedListResponse(employee, accessibleStores)).toList();
        return APIResponse.ok(list);
    }

    @GetMapping("/{id}")
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<EmployeeResponse>> getEmployee(@PathVariable Long id) {
        return employeeService.getEmployeeById(id)
                .map(e -> APIResponse.ok(EmployeeMapper.toResponse(e)))
                .orElse(APIResponse.error("Employee not found", org.springframework.http.HttpStatus.NOT_FOUND));
    }

    @GetMapping("/business/{businessId}")
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<List<EmployeeResponse>>> getAllEmployeesByBusiness(@PathVariable Long businessId) {
        List<EmployeeResponse> list = employeeService.getEmployeesByBusinessId(businessId)
                .stream()
                .map(EmployeeMapper::toResponse).collect(Collectors.toList());
        return APIResponse.ok(list);
    }

    @GetMapping("/{id}/store-assignment")
    @RequirePermission("user.update")
    public ResponseEntity<APIResponse<EmployeeService.StoreAssignment>> getStoreAssignment(@PathVariable Long id) {
        return APIResponse.ok(employeeService.getStoreAssignment(id));
    }

    @GetMapping("/store/{storeId}")
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<List<EmployeeResponse>>> getAllEmployeesByStore(@PathVariable Long storeId) {
        List<Long> accessibleStores = securityContextService.getAccessibleStoreIds();
        List<EmployeeResponse> list = employeeService.getEmployeesByStoreId(storeId)
                .stream()
                .map(employee -> EmployeeMapper.toScopedListResponse(employee, accessibleStores))
                .collect(Collectors.toList());
        return APIResponse.ok(list);
    }

    @PostMapping
    @RequirePermission("user.create")
    @Transactional
    public ResponseEntity<APIResponse<EmployeeResponse>> createEmployee(@RequestBody EmployeeRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body is required");
        }
        if (request.getStoreIds() != null) {
            throw new IllegalArgumentException("Use storeId when creating an employee");
        }
        if (request.getBusinessId() == null && request.getStoreId() == null) {
            throw new IllegalArgumentException("businessId or storeId is required");
        }
        if (request.getName() == null || request.getName().trim().isEmpty()) {
            String first = request.getFirstName() != null ? request.getFirstName() : "";
            String last = request.getLastName() != null ? request.getLastName() : "";
            String sur = request.getSurName() != null ? request.getSurName() : "";
            request.setName((first + " " + last + " " + sur).trim());
        }
        Employee employee = EmployeeMapper.toDomain(request);
        if (request.getUserId() == null || request.getUserId() <= 0) {
            if (request.getEmail() == null || request.getEmail().isBlank()) {
                throw new IllegalArgumentException("userId or email is required");
            }
            employeeService.authorizeProvisioning(employee);
            User user = createUserIfNotExists(request);
            employee.setUserId(user.getId());
        }
        Employee created = employeeService.createEmployee(employee);
        return APIResponse.ok(EmployeeMapper.toResponse(created));
    }

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String PASSWORD_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#$%&*";

    private User createUserIfNotExists(EmployeeRequest request) {
        return userService.findUserIdByIdOrEmail(request.getUserId(), request.getEmail()).orElseGet(() -> {
            String tempPassword = generateSecurePassword(12);
            User newUser = new User();
            newUser.setFullName(request.getName());
            newUser.setEmail(request.getEmail());
            newUser.setPassword(tempPassword);
            newUser.setEnabled(true);
            newUser.setVerified(1);
            newUser.setAccountNonLocked(true);
            newUser.setAccountNonExpired(true);
            newUser.setCredentialsNonExpired(true);
            newUser.setMustChangePassword(true);
            User created = userService.createUserWithHashedPassword(newUser);
            String email = request.getEmail();
            String name = request.getName();
            accountMailService.afterCommit(() -> accountMailService.sendInvite(email, name, tempPassword));
            return created;
        });
    }

    private String generateSecurePassword(int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(PASSWORD_CHARS.charAt(SECURE_RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }

    @PutMapping("/{id}")
    @RequirePermission("user.update")
    public ResponseEntity<APIResponse<EmployeeResponse>> updateEmployee(
            @PathVariable Long id,
            @RequestBody EmployeeRequest request) {
        if (request.getName() == null || request.getName().trim().isEmpty()) {
            String first = request.getFirstName() != null ? request.getFirstName() : "";
            String last = request.getLastName() != null ? request.getLastName() : "";
            String sur = request.getSurName() != null ? request.getSurName() : "";
            request.setName((first + " " + last + " " + sur).trim());
        }
        Employee updated = employeeService.updateEmployee(id, EmployeeMapper.toDomain(request));
        return APIResponse.ok(EmployeeMapper.toScopedListResponse(updated, securityContextService.getAccessibleStoreIds()));
    }

    @PostMapping("/{id}/password-reset")
    @RequirePermission("user.update")
    public ResponseEntity<APIResponse<String>> requestPasswordReset(@PathVariable Long id) {
        Employee employee = employeeService.getEmployeeById(id)
                .orElseThrow(() -> new jakarta.persistence.EntityNotFoundException("Employee not found"));
        String email = employee.getEmail();
        if ((email == null || email.isBlank()) && employee.getUserId() != null) {
            email = userService.getUserById(employee.getUserId()).map(User::getEmail).orElse(null);
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("Employee email is required");
        }
        passwordResetService.sendResetEmail(email);
        return APIResponse.success("Password reset instructions have been sent");
    }

    @PostMapping("/{id}/deactivate")
    @RequirePermission("user.update")
    public ResponseEntity<APIResponse<EmployeeResponse>> deactivateEmployee(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        Employee deactivated = employeeService.deactivateEmployee(id, reason);
        return APIResponse.ok(EmployeeMapper.toResponse(deactivated));
    }

    @PostMapping("/{id}/activate")
    @RequirePermission("user.update")
    public ResponseEntity<APIResponse<EmployeeResponse>> activateEmployee(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        Employee activated = employeeService.activateEmployee(id, reason);
        return APIResponse.ok(EmployeeMapper.toResponse(activated));
    }

    @GetMapping("/{id}/history")
    @RequirePermission("user.read")
    public ResponseEntity<APIResponse<biz.craftline.server.feature.membership.api.dto.MembershipHistoryResponse>> getEmployeeHistory(
            @PathVariable Long id) {
        EmployeeService.EmployeeHistory history = employeeService.getEmployeeHistory(id);
        return APIResponse.ok(biz.craftline.server.feature.membership.api.mapper.MembershipMapper.toHistoryResponse(
                history.membershipId(),
                history.statusHistory(),
                history.roleAssignmentHistory(),
                history.profileHistory(),
                history.employmentPeriods()));
    }

    @DeleteMapping("/{id}")
    @RequirePermission("user.delete")
    public ResponseEntity<APIResponse<EmployeeResponse>> deleteEmployee(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        // Soft-delete: deactivate membership instead of hard delete
        Employee deactivated = employeeService.deleteEmployee(id, reason);
        return APIResponse.ok(EmployeeMapper.toResponse(deactivated));
    }
}
