package com.smartshop.modules.catalog.repository;

import com.smartshop.modules.catalog.entity.ProductModerationAction;
import com.smartshop.modules.catalog.entity.ProductModerationLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductModerationLogRepository extends JpaRepository<ProductModerationLog, Long> {

    @Query("""
        SELECT l FROM ProductModerationLog l
        WHERE (:productId IS NULL OR l.productId = :productId)
          AND (:actorUserId IS NULL OR l.actorUser.id = :actorUserId)
          AND (:action IS NULL OR l.action = :action)
        ORDER BY l.createdAt DESC, l.id DESC
        """)
    Page<ProductModerationLog> findForAdmin(
        @Param("productId") Long productId,
        @Param("actorUserId") Long actorUserId,
        @Param("action") ProductModerationAction action,
        Pageable pageable
    );
}
