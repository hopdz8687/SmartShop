package com.smartshop.modules.user.repository;

import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    long countByStatus(UserStatus status);

    @Query(value = "SELECT * FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<User> lockByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT u FROM User u
        WHERE u.deletedAt IS NULL
          AND u.status = com.smartshop.modules.user.entity.UserStatus.ACTIVE
          AND (:excludeUserId IS NULL OR u.id <> :excludeUserId)
          AND (:keyword IS NULL OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY u.fullName ASC, u.id ASC
        """)
    List<User> searchActiveChatTargets(
        @Param("keyword") String keyword,
        @Param("excludeUserId") Long excludeUserId,
        Pageable pageable
    );
}
