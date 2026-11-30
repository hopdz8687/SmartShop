package com.smartshop.modules.voucher.repository;

import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface VoucherUsageRepository extends JpaRepository<VoucherUsage, Long> {

    long countByVoucherIdAndUserIdAndStatus(Long voucherId, Long userId, VoucherUsageStatus status);

    @Query(
        value = "SELECT id FROM voucher_usages WHERE voucher_id = :voucherId AND user_id = :userId AND status = 'APPLIED' FOR UPDATE",
        nativeQuery = true
    )
    List<Long> findAppliedIdsForUpdate(@Param("voucherId") Long voucherId, @Param("userId") Long userId);

    List<VoucherUsage> findByOrderId(Long orderId);

    List<VoucherUsage> findBySellerOrderId(Long sellerOrderId);

    List<VoucherUsage> findBySellerOrderIdAndStatus(Long sellerOrderId, VoucherUsageStatus status);

    List<VoucherUsage> findByOrderIdAndSellerOrderIdIsNullAndStatus(Long orderId, VoucherUsageStatus status);

    @Query("""
        SELECT vu FROM VoucherUsage vu
        JOIN FETCH vu.voucher v
        LEFT JOIN FETCH vu.sellerOrder so
        LEFT JOIN FETCH so.store s
        WHERE vu.order.id IN :orderIds
          AND vu.status = :status
        ORDER BY vu.id ASC
    """)
    List<VoucherUsage> findWithDetailsByOrderIdInAndStatus(
        @Param("orderIds") List<Long> orderIds,
        @Param("status") VoucherUsageStatus status
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE VoucherUsage vu
        SET vu.status = com.smartshop.modules.voucher.entity.VoucherUsageStatus.RELEASED,
            vu.updatedAt = :now
        WHERE vu.id = :usageId
          AND vu.status = com.smartshop.modules.voucher.entity.VoucherUsageStatus.APPLIED
    """)
    int releaseIfApplied(@Param("usageId") Long usageId, @Param("now") LocalDateTime now);
}
