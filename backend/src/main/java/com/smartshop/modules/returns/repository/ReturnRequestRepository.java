package com.smartshop.modules.returns.repository;

import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Optional;
import java.util.Set;

public interface ReturnRequestRepository extends JpaRepository<ReturnRequest, Long> {

    boolean existsBySellerOrderIdAndStatusIn(Long sellerOrderId, Collection<ReturnRequestStatus> statuses);

    @Query("""
        SELECT DISTINCT rr.sellerOrder.id
        FROM ReturnRequest rr
        WHERE rr.sellerOrder.id IN :sellerOrderIds
          AND rr.status IN :statuses
        """)
    Set<Long> findLockedSellerOrderIds(
        @Param("sellerOrderIds") Collection<Long> sellerOrderIds,
        @Param("statuses") Collection<ReturnRequestStatus> statuses
    );

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.order", "customer", "store", "returnProvider"})
    Optional<ReturnRequest> findWithDetailsById(Long id);

    @EntityGraph(attributePaths = {"customer", "store", "store.user"})
    @Query("SELECT r FROM ReturnRequest r WHERE r.id = :id")
    Optional<ReturnRequest> findAccessScopeById(@Param("id") Long id);

    @Query(value = "SELECT * FROM return_requests WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<ReturnRequest> lockByIdForUpdate(@Param("id") Long id);

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.order", "customer", "store", "returnProvider"})
    Page<ReturnRequest> findByCustomerIdOrderByCreatedAtDescIdDesc(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.order", "customer", "store", "returnProvider"})
    @Query("""
        SELECT r FROM ReturnRequest r
        WHERE r.store.id = :storeId
          AND (:status IS NULL OR r.status = :status)
        ORDER BY r.createdAt DESC, r.id DESC
        """)
    Page<ReturnRequest> findByStoreIdAndOptionalStatus(
        @Param("storeId") Long storeId,
        @Param("status") ReturnRequestStatus status,
        Pageable pageable
    );

    @EntityGraph(attributePaths = {"sellerOrder", "sellerOrder.order", "customer", "store", "returnProvider"})
    @Query("""
        SELECT r FROM ReturnRequest r
        WHERE (:status IS NULL OR r.status = :status)
          AND (:keyword IS NULL
               OR LOWER(r.returnCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(r.sellerOrder.sellerOrderCode) LIKE LOWER(CONCAT('%', :keyword, '%'))
               OR LOWER(r.store.storeName) LIKE LOWER(CONCAT('%', :keyword, '%')))
        ORDER BY r.createdAt DESC, r.id DESC
        """)
    Page<ReturnRequest> findAllForAdmin(
        @Param("status") ReturnRequestStatus status,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'CANCELLED',
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.customer.id = :customerId
          AND r.status IN ('REQUESTED', 'APPROVED')
        """)
    int cancelByCustomerIfAllowed(
        @Param("id") Long id,
        @Param("customerId") Long customerId,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'APPROVED',
            r.sellerResponseNote = :note,
            r.reviewedByUser.id = :reviewerId,
            r.reviewedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.store.id = :storeId
          AND r.status = 'REQUESTED'
        """)
    int approveBySellerIfRequested(
        @Param("id") Long id,
        @Param("storeId") Long storeId,
        @Param("reviewerId") Long reviewerId,
        @Param("note") String note,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'REJECTED',
            r.sellerResponseNote = :note,
            r.reviewedByUser.id = :reviewerId,
            r.reviewedAt = :now,
            r.rejectedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.store.id = :storeId
          AND r.status = 'REQUESTED'
        """)
    int rejectBySellerIfRequested(
        @Param("id") Long id,
        @Param("storeId") Long storeId,
        @Param("reviewerId") Long reviewerId,
        @Param("note") String note,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'DISPUTED',
            r.disputeReason = :reason,
            r.disputedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.customer.id = :customerId
          AND r.status = 'REJECTED'
        """)
    int disputeByCustomerIfRejected(
        @Param("id") Long id,
        @Param("customerId") Long customerId,
        @Param("reason") String reason,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'RETURN_SHIPPED',
            r.returnProvider.id = :providerId,
            r.returnTrackingCode = :trackingCode,
            r.returnShippedAt = :shippedAt,
            r.sellerResponseNote = COALESCE(:note, r.sellerResponseNote),
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.store.id = :storeId
          AND r.status = 'APPROVED'
        """)
    int markReturnShippedIfApproved(
        @Param("id") Long id,
        @Param("storeId") Long storeId,
        @Param("providerId") Long providerId,
        @Param("trackingCode") String trackingCode,
        @Param("shippedAt") LocalDateTime shippedAt,
        @Param("note") String note,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'RETURN_RECEIVED',
            r.restock = :restock,
            r.receivedByUser.id = :receiverId,
            r.receivedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.status = 'RETURN_SHIPPED'
        """)
    int markReturnReceivedIfShipped(
        @Param("id") Long id,
        @Param("restock") boolean restock,
        @Param("receiverId") Long receiverId,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = :targetStatus,
            r.includeShippingFee = :includeShippingFee,
            r.refundAmount = :refundAmount,
            r.adminResolutionNote = :note,
            r.reviewedByUser.id = :adminId,
            r.reviewedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.status = 'DISPUTED'
        """)
    int resolveDisputeIfDisputed(
        @Param("id") Long id,
        @Param("targetStatus") ReturnRequestStatus targetStatus,
        @Param("includeShippingFee") boolean includeShippingFee,
        @Param("refundAmount") BigDecimal refundAmount,
        @Param("adminId") Long adminId,
        @Param("note") String note,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE ReturnRequest r
        SET r.status = 'REFUNDED',
            r.includeShippingFee = :includeShippingFee,
            r.refundAmount = :refundAmount,
            r.refundReference = :refundReference,
            r.adminResolutionNote = COALESCE(:note, r.adminResolutionNote),
            r.refundedByUser.id = :adminId,
            r.refundedAt = :now,
            r.updatedAt = :now
        WHERE r.id = :id
          AND r.status = 'RETURN_RECEIVED'
        """)
    int markRefundedIfReceived(
        @Param("id") Long id,
        @Param("includeShippingFee") boolean includeShippingFee,
        @Param("refundAmount") BigDecimal refundAmount,
        @Param("refundReference") String refundReference,
        @Param("note") String note,
        @Param("adminId") Long adminId,
        @Param("now") LocalDateTime now
    );

    @Query("""
        SELECT CASE WHEN COUNT(r) > 0 THEN true ELSE false END
        FROM ReturnRequest r
        WHERE (:publicUrl IS NOT NULL AND r.evidenceUrls LIKE CONCAT('%', :publicUrl, '%'))
           OR r.evidenceUrls LIKE CONCAT('%', :storageKey, '%')
        """)
    boolean existsByEvidenceUrlsReference(
        @Param("publicUrl") String publicUrl,
        @Param("storageKey") String storageKey
    );
}
