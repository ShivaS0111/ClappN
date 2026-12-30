package biz.craftline.server.feature.usermanagement.api.mapper;

import biz.craftline.server.feature.usermanagement.api.dto.UserDto;
import biz.craftline.server.feature.usermanagement.api.dto.UserCreateRequest;
import biz.craftline.server.feature.usermanagement.api.dto.UserUpdateRequest;
import biz.craftline.server.feature.usermanagement.domain.model.AuthUser;
import biz.craftline.server.feature.usermanagement.domain.model.Permission;
import biz.craftline.server.feature.usermanagement.domain.model.Role;
import biz.craftline.server.feature.usermanagement.domain.model.User;
import biz.craftline.server.feature.usermanagement.infra.entity.PermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.RoleEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserAllowedPermissionEntity;
import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;

import java.util.List;

public class UserMapper {
    public static UserDto toDto(User user) {
        UserDto dto = new UserDto();
        dto.setId(user.getId());
        dto.setFullName(user.getFullName());
        dto.setEmail(user.getEmail());
        dto.setEnabled(user.isEnabled());
        dto.setVerified(user.getVerified());
        dto.setIsAccountNonExpired(user.isAccountNonExpired());
        dto.setIsAccountNonLocked(user.isAccountNonLocked());
        dto.setIsCredentialsNonExpired(user.isCredentialsNonExpired());
        dto.setMustChangePassword(user.isMustChangePassword());
        return dto;
    }

    public static User toDomain(UserEntity entity) {
        User user = new User();
        user.setId(entity.getId());
        user.setFullName(entity.getFullName());
        user.setEmail(entity.getEmail());
        user.setPassword(entity.getPassword());
        user.setEnabled(entity.isEnabled());
        user.setVerified(entity.getVerified());
        user.setAccountNonExpired(entity.isAccountNonExpired());
        user.setAccountNonLocked(entity.isAccountNonLocked());
        user.setCredentialsNonExpired(entity.isCredentialsNonExpired());
        user.setMustChangePassword(entity.isMustChangePassword());
        return user;
    }

    public static AuthUser toAuthUser(UserEntity entity) {
        AuthUser user = new AuthUser();
        user.setId(entity.getId());
        user.setFullName(entity.getFullName());
        user.setEmail(entity.getEmail());
        user.setPassword(entity.getPassword());
        user.setEnabled(entity.isEnabled());
        user.setVerified(entity.getVerified());
        user.setAccountNonExpired(entity.isAccountNonExpired());
        user.setAccountNonLocked(entity.isAccountNonLocked());
        user.setCredentialsNonExpired(entity.isCredentialsNonExpired());
        user.setMustChangePassword(entity.isMustChangePassword());

        List<Role> roles = entity.getRoles().stream().map(RoleMapper::toDomain).toList();
        user.setRoles(roles.stream().map(Role::getName).toList());

        // Compute effective permissions: start with role permissions, add user-allowed, remove user-denied
        List<String> rolePermissions = entity.getRoles().stream()
                .map(RoleEntity::getPermissions)
                .flatMap(perms -> perms.stream().map(PermissionEntity::getName))
                .toList();

        List<String> allowed = entity.getAllowedPermissions().stream()
                .map(p -> p.getPermission().getName()).toList();

        List<String> denied = entity.getDeniedPermissions().stream()
                .map(p -> p.getPermission().getName()).toList();

        // apply hierarchy
        java.util.Set<String> finalPermissions = new java.util.HashSet<>(rolePermissions);
        finalPermissions.addAll(allowed);
        denied.forEach(finalPermissions::remove);
        user.setPermissions(finalPermissions.stream().toList());

        user.setAllowedPermissions(allowed);
        user.setDeniedPermissions(denied);

        return user;
    }

    public static UserEntity toEntity(User user) {
        UserEntity entity = new UserEntity();
        entity.setId(user.getId());
        entity.setFullName(user.getFullName());
        entity.setEmail(user.getEmail());
        entity.setPassword(user.getPassword());
        entity.setEnabled(user.isEnabled());
        // Avoid accidental unboxing of a possibly-null Integer which can cause NPE.
        Integer verified = user.getVerified();
        entity.setVerified(verified != null ? verified : 0);
        entity.setMustChangePassword(user.isMustChangePassword());
        return entity;
    }

    public static User toDomain(UserCreateRequest req) {
        User user = new User();
        user.setFullName(req.getFullName());
        user.setEmail(req.getEmail());
        user.setPassword(req.getPassword());
        user.setEnabled(true);
        user.setVerified(0);
        return user;
    }

    public static void updateDomain(User user, UserUpdateRequest req) {
        if (req.getFullName() != null) user.setFullName(req.getFullName());
        if (req.getEmail() != null) user.setEmail(req.getEmail());
        if (req.getEnabled() != null) user.setEnabled(req.getEnabled());
    }
}

