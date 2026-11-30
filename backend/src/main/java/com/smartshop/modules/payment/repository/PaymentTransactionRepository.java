package com.smartshop.modules.payment.repository;

import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.user.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {

    Optional<PaymentTransaction> findByTxnRef(String txnRef);

    @Query("SELECT pt.id, pt.order.id FROM PaymentTransaction pt WHERE pt.txnRef = :txnRef")
    List<Object[]> findIdAndOrderIdByTxnRef(@Param("txnRef") String txnRef);

    @EntityGraph(attributePaths = {"order", "user"})
    Optional<PaymentTransaction> findWithOrderAndUserByTxnRef(String txnRef);

    @Query(value = "SELECT * FROM payment_transactions WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<PaymentTransaction> findLockedById(@Param("id") Long id);

    @Query(
        value = "SELECT * FROM payment_transactions WHERE order_id = :orderId AND status = 'PENDING' FOR UPDATE",
        nativeQuery = true
    )
    List<PaymentTransaction> findLockedPendingByOrderId(@Param("orderId") Long orderId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = :targetStatus,
            pt.updatedAt = :now
        WHERE pt.id = :id
          AND pt.status = 'PENDING'
        """)
    int closePendingTransaction(
        @Param("id") Long id,
        @Param("targetStatus") PaymentTransactionStatus targetStatus,
        @Param("now") LocalDateTime now
    );

    boolean existsByOrderIdAndStatus(Long orderId, PaymentTransactionStatus status);

    boolean existsByOrderIdAndStatusIn(Long orderId, Collection<PaymentTransactionStatus> statuses);

    boolean existsByOrderIdAndStatusAndReconciliationOutcome(
        Long orderId,
        PaymentTransactionStatus status,
        ReconciliationOutcome outcome
    );

    List<PaymentTransaction> findByOrderIdOrderByCreatedAtDescIdDesc(Long orderId);

    @Query("""
        SELECT DISTINCT pt.order.id
        FROM PaymentTransaction pt
        WHERE pt.status = com.smartshop.modules.payment.entity.PaymentTransactionStatus.PENDING
          AND pt.expiresAt <= :now
        ORDER BY pt.order.id ASC
        """)
    List<Long> findDistinctOrderIdsWithExpiredPendingTransactions(
        @Param("now") LocalDateTime now,
        Pageable pageable
    );

    @Query("SELECT pt.order.id FROM PaymentTransaction pt WHERE pt.id = :id")
    Optional<Long> findOrderIdById(@Param("id") Long id);

    @Query("""
        SELECT pt FROM PaymentTransaction pt
        JOIN FETCH pt.order o
        JOIN FETCH pt.user u
        LEFT JOIN FETCH pt.reconciledByUser rbu
        WHERE pt.id = :id
        """)
    Optional<PaymentTransaction> findDetailedById(@Param("id") Long id);

    @Query(
        value = """
            SELECT pt FROM PaymentTransaction pt
            JOIN FETCH pt.order o
            JOIN FETCH pt.user u
            WHERE (:status IS NULL OR pt.status = :status)
              AND (:orderId IS NULL OR o.id = :orderId)
              AND (:keyword IS NULL
                   OR LOWER(pt.txnRef) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(o.orderCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """,
        countQuery = """
            SELECT COUNT(pt) FROM PaymentTransaction pt
            JOIN pt.order o
            WHERE (:status IS NULL OR pt.status = :status)
              AND (:orderId IS NULL OR o.id = :orderId)
              AND (:keyword IS NULL
                   OR LOWER(pt.txnRef) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(o.orderCode) LIKE LOWER(CONCAT('%', :keyword, '%')))
            """
    )
    Page<PaymentTransaction> findForAdminReconciliation(
        @Param("status") PaymentTransactionStatus status,
        @Param("orderId") Long orderId,
        @Param("keyword") String keyword,
        Pageable pageable
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = 'RECONCILED',
            pt.reconciliationOutcome = :outcome,
            pt.reconciledRefundAmount = :refundAmount,
            pt.reconciliationReference = :reference,
            pt.reconciliationNote = :note,
            pt.reconciledAt = :reconciledAt,
            pt.reconciledByUser = :reconciledByUser,
            pt.updatedAt = :now
        WHERE pt.id = :id
          AND pt.status = 'RECONCILIATION_REQUIRED'
        """)
    int reconcileIfReconciliationRequired(
        @Param("id") Long id,
        @Param("outcome") ReconciliationOutcome outcome,
        @Param("refundAmount") java.math.BigDecimal refundAmount,
        @Param("reference") String reference,
        @Param("note") String note,
        @Param("reconciledAt") LocalDateTime reconciledAt,
        @Param("reconciledByUser") User reconciledByUser,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = 'EXPIRED',
            pt.updatedAt = :now
        WHERE pt.order.id = :orderId
          AND pt.status = 'PENDING'
          AND pt.expiresAt <= :now
        """)
    int expirePendingByOrderId(@Param("orderId") Long orderId, @Param("now") LocalDateTime now);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = 'SUCCEEDED',
            pt.gatewayTransactionNo = :gatewayTransactionNo,
            pt.gatewayResponseCode = :gatewayResponseCode,
            pt.bankCode = :bankCode,
            pt.payDate = :payDate,
            pt.paidAt = :paidAt,
            pt.updatedAt = :now
        WHERE pt.id = :id
          AND pt.status = 'PENDING'
        """)
    int markSucceededIfPending(
        @Param("id") Long id,
        @Param("gatewayTransactionNo") String gatewayTransactionNo,
        @Param("gatewayResponseCode") String gatewayResponseCode,
        @Param("bankCode") String bankCode,
        @Param("payDate") String payDate,
        @Param("paidAt") LocalDateTime paidAt,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = 'FAILED',
            pt.gatewayTransactionNo = :gatewayTransactionNo,
            pt.gatewayResponseCode = :gatewayResponseCode,
            pt.bankCode = :bankCode,
            pt.payDate = :payDate,
            pt.updatedAt = :now
        WHERE pt.id = :id
          AND pt.status = 'PENDING'
        """)
    int markFailedIfPending(
        @Param("id") Long id,
        @Param("gatewayTransactionNo") String gatewayTransactionNo,
        @Param("gatewayResponseCode") String gatewayResponseCode,
        @Param("bankCode") String bankCode,
        @Param("payDate") String payDate,
        @Param("now") LocalDateTime now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
        UPDATE PaymentTransaction pt
        SET pt.status = 'RECONCILIATION_REQUIRED',
            pt.gatewayTransactionNo = :gatewayTransactionNo,
            pt.gatewayResponseCode = :gatewayResponseCode,
            pt.bankCode = :bankCode,
            pt.payDate = :payDate,
            pt.reconciliationNote = :reconciliationNote,
            pt.updatedAt = :now
        WHERE pt.id = :id
          AND pt.status IN :allowedStatuses
        """)
    int markReconciliationRequiredIfStatusIn(
        @Param("id") Long id,
        @Param("allowedStatuses") Collection<PaymentTransactionStatus> allowedStatuses,
        @Param("gatewayTransactionNo") String gatewayTransactionNo,
        @Param("gatewayResponseCode") String gatewayResponseCode,
        @Param("bankCode") String bankCode,
        @Param("payDate") String payDate,
        @Param("reconciliationNote") String reconciliationNote,
        @Param("now") LocalDateTime now
    );
}
