package com.smartshop.modules.payment.dto;

import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
public class AdminReconcileTransactionRequest {

    @NotNull(message = "Reconciliation outcome is required")
    private ReconciliationOutcome outcome;

    @DecimalMin(value = "0.00", message = "Refund amount must not be negative")
    private BigDecimal refundAmount;

    @Size(max = 120, message = "Reconciliation reference must not exceed 120 characters")
    private String reconciliationReference;

    @NotBlank(message = "Reconciliation note is required")
    @Size(max = 1000, message = "Reconciliation note must not exceed 1000 characters")
    private String reconciliationNote;
}
