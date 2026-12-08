package com.smartshop.modules.user.repository;

import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSub(String googleSub);

    boolean existsByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByUsernameAndIdNot(String username, Long id);

    Optional<User> findByIdAndStatusAndDeletedAtIsNull(Long id, UserStatus status);

    boolean existsByEmailAndIdNot(String email, Long id);

    long countByStatus(UserStatus status);

    @Query(value = "SELECT * FROM users WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<User> lockByIdForUpdate(@Param("id") Long id);

    @Query(value = """
        SELECT DISTINCT u.id FROM users u
        INNER JOIN user_roles ur ON ur.user_id = u.id
        INNER JOIN roles r ON r.id = ur.role_id
        WHERE r.name = 'ADMIN'
          AND u.deleted_at IS NULL
          AND u.status = 'ACTIVE'
        FOR UPDATE
        """, nativeQuery = true)
    List<Long> lockActiveAdminIds();

    @Query(
        value = """
            SELECT u FROM User u
            WHERE (
                (:deletedOnly = true AND u.deletedAt IS NOT NULL)
                OR (:deletedOnly = false AND (:includeDeleted = true OR u.deletedAt IS NULL))
              )
              AND (:status IS NULL OR u.status = :status)
              AND (:role IS NULL OR EXISTS (
                  SELECT 1 FROM UserRole ur
                  WHERE ur.user.id = u.id AND ur.role.name = :role
              ))
              AND (
                  :keyword IS NULL
                  OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR (:idKeyword IS NOT NULL AND u.id = :idKeyword)
              )
            """,
        countQuery = """
            SELECT COUNT(u) FROM User u
            WHERE (
                (:deletedOnly = true AND u.deletedAt IS NOT NULL)
                OR (:deletedOnly = false AND (:includeDeleted = true OR u.deletedAt IS NULL))
              )
              AND (:status IS NULL OR u.status = :status)
              AND (:role IS NULL OR EXISTS (
                  SELECT 1 FROM UserRole ur
                  WHERE ur.user.id = u.id AND ur.role.name = :role
              ))
              AND (
                  :keyword IS NULL
                  OR LOWER(u.fullName) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR LOWER(u.email) LIKE LOWER(CONCAT('%', :keyword, '%'))
                  OR (:idKeyword IS NOT NULL AND u.id = :idKeyword)
              )
            """
    )
    Page<User> searchForAdmin(
        @Param("keyword") String keyword,
        @Param("idKeyword") Long idKeyword,
        @Param("role") String role,
        @Param("status") UserStatus status,
        @Param("includeDeleted") boolean includeDeleted,
        @Param("deletedOnly") boolean deletedOnly,
        Pageable pageable
    );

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

    @Query("""
        SELECT CASE WHEN COUNT(u) > 0 THEN true ELSE false END
        FROM User u
        WHERE (:publicUrl IS NOT NULL AND u.avatarUrl = :publicUrl)
           OR u.avatarUrl LIKE CONCAT('%/', :storageKey)
        """)
    boolean existsByAvatarUrlReference(
        @Param("publicUrl") String publicUrl,
        @Param("storageKey") String storageKey
    );

    @Query("""
        SELECT DISTINCT u.avatarUrl
        FROM User u
        WHERE u.avatarUrl IN :urls
        """)
    List<String> findReferencedAvatarUrls(@Param("urls") java.util.Collection<String> urls);
}
