package biz.craftline.server.feature.usermanagement.infra.repository;

import biz.craftline.server.feature.usermanagement.infra.entity.UserEntity;
import biz.craftline.server.config.security.AccountSessionState;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface UserRepository extends JpaRepository<UserEntity, Long> {
    Optional<UserEntity> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from user u where u.email = :email")
    Optional<UserEntity> findByEmailForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from user u where u.id = :id")
    Optional<UserEntity> findByIdForUpdate(@Param("id") Long id);

    @Query("select new biz.craftline.server.config.security.AccountSessionState(u.id, u.sessionVersion, u.enabled, u.verified, u.accountNonLocked, u.accountNonExpired, u.credentialsNonExpired) from user u where u.email = :email")
    Optional<AccountSessionState> findSessionStateByEmail(@Param("email") String email);

    @Query("SELECT u FROM user u " +
           "LEFT JOIN FETCH u.roles r " +
           "LEFT JOIN FETCH r.permissions p " +
           "LEFT JOIN FETCH u.allowedPermissions ap " +
           "LEFT JOIN FETCH u.deniedPermissions dp " +
           "WHERE u.email = :email")
    Optional<UserEntity> findByEmailWithRolesAndPermissions(@Param("email") String email);

    @Query("""
        SELECT u FROM user u
        WHERE (:userId IS NULL OR u.id = :userId)
          AND (:email IS NULL OR u.email = :email)
    """)
    Optional<UserEntity> findUser(Long userId, String email);

    Optional<UserEntity> findByIdOrEmail(Long userId, String email);
}

