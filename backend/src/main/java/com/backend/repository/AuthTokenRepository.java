package com.backend.repository;
import com.backend.entity.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {
    Optional<AuthToken> findByJti(String jti);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<AuthToken> findByJtiAndTokenHash(String jti, String tokenHash);

    @Modifying
    @Query("UPDATE AuthToken t SET t.revokedAt = CURRENT_TIMESTAMP WHERE t.userId = :userId AND t.revokedAt IS NULL")
    int revokeAllByUser(@Param("userId") Long userId);

    @Modifying
    @Query("DELETE FROM AuthToken t WHERE (t.expiresAt < CURRENT_TIMESTAMP) OR (t.revokedAt IS NOT NULL AND t.revokedAt < :cutoff) OR (t.expiresAt IS NULL AND t.issuedAt < :cutoff)")
    int cleanup(@Param("cutoff") java.time.LocalDateTime cutoff);
}
