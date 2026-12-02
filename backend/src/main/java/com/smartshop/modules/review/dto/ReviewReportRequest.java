package com.smartshop.modules.review.dto;

import com.smartshop.modules.review.entity.ReviewReportReason;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReviewReportRequest {

    @NotNull(message = "Reason code is required")
    private ReviewReportReason reasonCode;

    @Size(max = 1000, message = "Reason detail must not exceed 1000 characters")
    private String reasonDetail;
}
