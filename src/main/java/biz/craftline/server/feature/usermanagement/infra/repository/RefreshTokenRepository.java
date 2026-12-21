package biz.craftline.server.feature.usermanagement.infra.repository;

import biz.craftline.server.feature.usermanagement.infra.entity.RefreshTokenEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, Long> {
    Optional<RefreshTokenEntity> findByToken(String token);
    void deleteByToken(String token);
    java.util.List<RefreshTokenEntity> findAllByUsername(String username);
    void deleteAllByUsername(String username);
    // find non-revoked token by token string
    Optional<RefreshTokenEntity> findByTokenAndRevokedFalse(String token);

    @Query("select t.username from RefreshTokenEntity t where t.token = :token")
    Optional<String> findUsernameByToken(@Param("token") String token);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from RefreshTokenEntity t where t.token = :token")
    Optional<RefreshTokenEntity> findByTokenForUpdate(@Param("token") String token);

    @Modifying
    @Query("update RefreshTokenEntity t set t.revoked = true where t.username = :username and t.revoked = false")
    int revokeAllByUsername(@Param("username") String username);
}

