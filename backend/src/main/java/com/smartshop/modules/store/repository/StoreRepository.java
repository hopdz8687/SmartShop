package com.smartshop.modules.store.repository;

import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StoreRepository extends JpaRepository<Store, Long> {

    Optional<Store> findByUserId(Long userId);

    boolean existsByUserId(Long userId);

    boolean existsBySlug(String slug);

    Optional<Store> findByIdAndStatusAndDeletedAtIsNull(Long id, StoreStatus status);

    @Query(value = "SELECT * FROM stores WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<Store> lockByIdForUpdate(@Param("id") Long id);

    @Query("""
        SELECT s FROM Store s
        JOIN FETCH s.user u
        WHERE s.deletedAt IS NULL
          AND s.status = com.smartshop.modules.store.entity.StoreStatus.ACTIVE
          AND u.deletedAt IS NULL
          AND u.status = com.smartshop.modules.user.entity.UserStatus.ACTIVE
          AND (:excludeOwnerUserId IS NULL OR u.id <> :excludeOwnerUserId)
          AND (:excludeStoreId IS NULL OR s.id <> :excludeStoreId)
          AND (:keyword IS NULL OR LOWER(s.storeName) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY s.storeName ASC, s.id ASC
        """)
    List<Store> searchActiveChatTargets(
        @Param("keyword") String keyword,
        @Param("excludeOwnerUserId") Long excludeOwnerUserId,
        @Param("excludeStoreId") Long excludeStoreId,
        Pageable pageable
    );
}
