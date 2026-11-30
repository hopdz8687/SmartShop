package com.smartshop.modules.returns.entity;

import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.store.entity.Store;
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
    name = "return_requests",
    uniqueConstraints = {
        @UniqueConstraint(name = "uk_return_requests_code", columnNames = "return_code")
    },
    indexes = {
        @Index(name = "idx_return_requests_seller_order_status", columnList = "seller_order_id,status"),
        @Index(name = "idx_return_requests_customer_created", columnList = "customer_id,created_at"),
        @Index(name = "idx_return_requests_store_status_created", columnList = "store_id,status,created_at"),
        @Index(name = "idx_return_requests_status_created", columnList = "status,created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReturnRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "return_code", nullable = false, length = 40)
    private String returnCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "seller_order_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_return_requests_seller_order")
    )
    private SellerOrder sellerOrder;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "customer_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_return_requests_customer")
    )
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "store_id",
        nullable = false,
        foreignKey = @ForeignKey(name = "fk_return_requests_store")
    )
    private Store store;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason_type", nullable = false, length = 30)
    private ReturnReasonType reasonType;

    @Column(name = "reason_detail", nullable = false, length = 1000)
    private String reasonDetail;

    @Column(name = "evidence_urls", length = 2000)
    private String evidenceUrls;

    @Column(name = "refund_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal refundAmount;

    @Column(name = "include_shipping_fee", nullable = false)
    @Builder.Default
    private Boolean includeShippingFee = Boolean.FALSE;

    @Column(name = "refund_bank_name", length = 150)
    private String refundBankName;

    @Column(name = "refund_bank_account", length = 100)
    private String refundBankAccount;

    @Column(name = "refund_account_holder", length = 150)
    private String refundAccountHolder;

    @Column(name = "refund_reference", length = 120)
    private String refundReference;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    private ReturnRequestStatus status = ReturnRequestStatus.REQUESTED;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "return_provider_id",
        foreignKey = @ForeignKey(name = "fk_return_requests_return_provider")
    )
    private ShippingProvider returnProvider;

    @Column(name = "return_tracking_code", length = 100)
    private String returnTrackingCode;

    @Column(name = "return_shipped_at")
    private LocalDateTime returnShippedAt;

    @Column(name = "restock")
    private Boolean restock;

    @Column(name = "seller_response_note", length = 1000)
    private String sellerResponseNote;

    @Column(name = "dispute_reason", length = 1000)
    private String disputeReason;

    @Column(name = "admin_resolution_note", length = 1000)
    private String adminResolutionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "reviewed_by_user_id",
        foreignKey = @ForeignKey(name = "fk_return_requests_reviewed_by")
    )
    private User reviewedByUser;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "rejected_at")
    private LocalDateTime rejectedAt;

    @Column(name = "disputed_at")
    private LocalDateTime disputedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "received_by_user_id",
        foreignKey = @ForeignKey(name = "fk_return_requests_received_by")
    )
    private User receivedByUser;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
        name = "refunded_by_user_id",
        foreignKey = @ForeignKey(name = "fk_return_requests_refunded_by")
    )
    private User refundedByUser;

    @Column(name = "refunded_at")
    private LocalDateTime refundedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
        if (status == null) status = ReturnRequestStatus.REQUESTED;
        if (includeShippingFee == null) includeShippingFee = Boolean.FALSE;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
}
