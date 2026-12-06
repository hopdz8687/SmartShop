package com.smartshop.modules.auth.repository;

import com.smartshop.modules.auth.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    @Query("SELECT t.user.id FROM PasswordResetToken t WHERE t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    @Query(value = "SELECT * FROM password_reset_tokens WHERE token_hash = :tokenHash FOR UPDATE", nativeQuery = true)
    Optional<PasswordResetToken> lockByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<PasswordResetToken> findTopByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PasswordResetToken t
        SET t.usedAt = :now
        WHERE t.user.id = :userId
          AND t.usedAt IS NULL
        """)
    int markAllUnusedAsUsedByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PasswordResetToken t
        SET t.usedAt = :now
        WHERE t.id = :tokenId
          AND t.usedAt IS NULL
        """)
    int markTokenAsUsedByIdIfUnused(@Param("tokenId") Long tokenId, @Param("now") LocalDateTime now);
}
