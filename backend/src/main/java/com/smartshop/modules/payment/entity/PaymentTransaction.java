package com.smartshop.modules.payment.entity;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.user.entity.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "payment_transactions",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_payment_transactions_txn_ref", columnNames = "txn_ref")
    },
    indexes = {
        @Index(name = "idx_pt_order_status", columnList = "order_id,status"),
        @Index(name = "idx_pt_status_expires", columnList = "status,expires_at"),
        @Index(name = "idx_pt_user_created", columnList = "user_id,created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PaymentTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "order_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_pt_order")
    )
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "user_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_pt_user")
    )
    private User user;

    @Column(name = "txn_ref", nullable = false, length = 64)
    private String txnRef;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    @Builder.Default
    private PaymentProvider provider = PaymentProvider.VNPAY;

    @Column(name = "amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private PaymentTransactionStatus status = PaymentTransactionStatus.PENDING;

    @Column(name = "gateway_transaction_no", length = 100)
    private String gatewayTransactionNo;

    @Column(name = "gateway_response_code", length = 20)
    private String gatewayResponseCode;

    @Column(name = "bank_code", length = 30)
    private String bankCode;

    @Column(name = "pay_date", length = 20)
    private String payDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "reconciliation_outcome", nullable = false, length = 30)
    @Builder.Default
    private ReconciliationOutcome reconciliationOutcome = ReconciliationOutcome.NONE;

    @Column(name = "reconciled_refund_amount", precision = 15, scale = 2)
    private BigDecimal reconciledRefundAmount;

    @Column(name = "reconciliation_reference", length = 120)
    private String reconciliationReference;

    @Column(name = "reconciliation_note", length = 1000)
    private String reconciliationNote;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "paid_at")
    private LocalDateTime paidAt;

    @Column(name = "reconciled_at")
    private LocalDateTime reconciledAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "reconciled_by_user_id",
        foreignKey = @ForeignKey(name = "fk_pt_reconciled_by")
    )
    private User reconciledByUser;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (provider == null) provider = PaymentProvider.VNPAY;
        if (status == null) status = PaymentTransactionStatus.PENDING;
        if (reconciliationOutcome == null) reconciliationOutcome = ReconciliationOutcome.NONE;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
