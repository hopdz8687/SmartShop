package com.smartshop.modules.payment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VnPayCreatePaymentResponse {

    private Long transactionId;
    private String txnRef;
    private String paymentUrl;
    private BigDecimal amount;
    private LocalDateTime expiresAt;
}
