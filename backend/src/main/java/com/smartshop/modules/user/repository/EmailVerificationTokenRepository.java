package com.smartshop.modules.user.repository;

import com.smartshop.modules.user.entity.EmailVerificationToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, Long> {

    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    @Query("SELECT t.user.id FROM EmailVerificationToken t WHERE t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(@Param("tokenHash") String tokenHash);

    @Query(value = "SELECT * FROM email_verification_tokens WHERE token_hash = :tokenHash FOR UPDATE", nativeQuery = true)
    Optional<EmailVerificationToken> lockByTokenHashForUpdate(@Param("tokenHash") String tokenHash);

    Optional<EmailVerificationToken> findTopByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    long countByUserIdAndCreatedAtAfter(Long userId, LocalDateTime since);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EmailVerificationToken t
        SET t.usedAt = :now
        WHERE t.user.id = :userId
          AND t.usedAt IS NULL
        """)
    int markAllUnusedAsUsedByUserId(@Param("userId") Long userId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE EmailVerificationToken t
        SET t.usedAt = :now
        WHERE t.id = :tokenId
          AND t.usedAt IS NULL
        """)
    int markTokenAsUsedByIdIfUnused(@Param("tokenId") Long tokenId, @Param("now") LocalDateTime now);
}
