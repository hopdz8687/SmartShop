package com.smartshop.modules.store.repository;

import com.smartshop.modules.store.entity.StoreFollower;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface StoreFollowerRepository extends JpaRepository<StoreFollower, Long> {

    long countByStoreId(Long storeId);

    boolean existsByStoreIdAndUserId(Long storeId, Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
        value = """
            INSERT IGNORE INTO store_followers (store_id, user_id, created_at)
            VALUES (:storeId, :userId, :now)
            """,
        nativeQuery = true
    )
    int insertIgnore(
        @Param("storeId") Long storeId,
        @Param("userId") Long userId,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM StoreFollower sf WHERE sf.store.id = :storeId AND sf.user.id = :userId")
    int deleteByStoreIdAndUserId(@Param("storeId") Long storeId, @Param("userId") Long userId);
}
