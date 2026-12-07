package com.smartshop.modules.returns.dto;

import com.smartshop.modules.order.dto.OrderItemResponse;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReturnRequestResponse {

    private Long id;
    private String returnCode;
    private Long sellerOrderId;
    private String sellerOrderCode;
    private Long orderId;
    private String orderCode;
    private Long customerId;
    private String customerName;
    private String customerPhone;
    private String shippingAddress;
    private Long storeId;
    private String storeName;
    private ReturnReasonType reasonType;
    private String reasonDetail;
    private String evidenceUrls;
    private BigDecimal refundAmount;
    private Boolean includeShippingFee;
    private String refundBankName;
    private String refundBankAccountMasked;
    private String refundAccountHolder;
    private String refundReference;
    private ReturnRequestStatus status;
    private Long returnProviderId;
    private String returnProviderName;
    private String returnTrackingCode;
    private LocalDateTime returnShippedAt;
    private Boolean restock;
    private String sellerResponseNote;
    private String disputeReason;
    private String adminResolutionNote;
    private LocalDateTime reviewedAt;
    private LocalDateTime rejectedAt;
    private LocalDateTime disputedAt;
    private LocalDateTime receivedAt;
    private LocalDateTime refundedAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    @Builder.Default
    private List<OrderItemResponse> items = List.of();

    public static ReturnRequestResponse from(ReturnRequest r, boolean includeBankDetails) {
        return from(r, includeBankDetails, List.of());
    }

    public static ReturnRequestResponse from(
        ReturnRequest r,
        boolean includeBankDetails,
        List<OrderItemResponse> items
    ) {
        return ReturnRequestResponse.builder()
            .id(r.getId())
            .returnCode(r.getReturnCode())
            .sellerOrderId(r.getSellerOrder().getId())
            .sellerOrderCode(r.getSellerOrder().getSellerOrderCode())
            .orderId(r.getSellerOrder().getOrder().getId())
            .orderCode(r.getSellerOrder().getOrder().getOrderCode())
            .customerId(r.getCustomer().getId())
            .customerName(r.getCustomer().getFullName())
            .customerPhone(r.getSellerOrder().getOrder().getRecipientPhone())
            .shippingAddress(formatShippingAddress(r))
            .storeId(r.getStore().getId())
            .storeName(r.getStore().getStoreName())
            .reasonType(r.getReasonType())
            .reasonDetail(r.getReasonDetail())
            .evidenceUrls(r.getEvidenceUrls())
            .refundAmount(r.getRefundAmount())
            .includeShippingFee(r.getIncludeShippingFee())
            .refundBankName(includeBankDetails ? r.getRefundBankName() : null)
            .refundBankAccountMasked(includeBankDetails ? maskAccount(r.getRefundBankAccount()) : null)
            .refundAccountHolder(includeBankDetails ? r.getRefundAccountHolder() : null)
            .refundReference(r.getRefundReference())
            .status(r.getStatus())
            .returnProviderId(r.getReturnProvider() != null ? r.getReturnProvider().getId() : null)
            .returnProviderName(r.getReturnProvider() != null ? r.getReturnProvider().getName() : null)
            .returnTrackingCode(r.getReturnTrackingCode())
            .returnShippedAt(r.getReturnShippedAt())
            .restock(r.getRestock())
            .sellerResponseNote(r.getSellerResponseNote())
            .disputeReason(r.getDisputeReason())
            .adminResolutionNote(r.getAdminResolutionNote())
            .reviewedAt(r.getReviewedAt())
            .rejectedAt(r.getRejectedAt())
            .disputedAt(r.getDisputedAt())
            .receivedAt(r.getReceivedAt())
            .refundedAt(r.getRefundedAt())
            .createdAt(r.getCreatedAt())
            .updatedAt(r.getUpdatedAt())
            .items(items != null ? items : List.of())
            .build();
    }

    private static String maskAccount(String account) {
        if (account == null || account.isBlank()) {
            return null;
        }
        String trimmed = account.trim();
        if (trimmed.length() <= 4) {
            return "****";
        }
        return "*".repeat(trimmed.length() - 4) + trimmed.substring(trimmed.length() - 4);
    }

    private static String formatShippingAddress(ReturnRequest r) {
        if (r.getSellerOrder() == null || r.getSellerOrder().getOrder() == null) {
            return null;
        }
        var order = r.getSellerOrder().getOrder();
        List<String> parts = java.util.stream.Stream.of(
                order.getShippingAddress(),
                order.getShippingWard(),
                order.getShippingDistrict(),
                order.getShippingProvince()
            )
            .filter(s -> s != null && !s.isBlank())
            .toList();
        return parts.isEmpty() ? null : String.join(", ", parts);
    }
}
