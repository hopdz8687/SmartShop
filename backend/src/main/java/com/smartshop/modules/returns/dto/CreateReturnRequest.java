package com.smartshop.modules.returns.dto;

import com.smartshop.modules.returns.entity.ReturnReasonType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateReturnRequest {

    @NotNull(message = "Reason type is required")
    private ReturnReasonType reasonType;

    @NotBlank(message = "Reason detail is required")
    @Size(max = 1000, message = "Reason detail must not exceed 1000 characters")
    private String reasonDetail;

    @Size(max = 2000, message = "Evidence URLs must not exceed 2000 characters")
    private String evidenceUrls;

    @Size(max = 6, message = "Maximum 6 media attachments are allowed")
    private List<Long> mediaIds;

    @Size(max = 150, message = "Refund bank name must not exceed 150 characters")
    private String refundBankName;

    @Size(max = 100, message = "Refund bank account must not exceed 100 characters")
    private String refundBankAccount;

    @Size(max = 150, message = "Refund account holder must not exceed 150 characters")
    private String refundAccountHolder;
}
