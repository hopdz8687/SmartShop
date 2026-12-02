package com.smartshop.modules.review.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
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
public class AdminReviewReportHandleRequest {

    @NotBlank(message = "Action is required")
    @Pattern(regexp = "RESOLVE_HIDE|DISMISS", message = "Action must be RESOLVE_HIDE or DISMISS")
    private String action;

    @Size(max = 1000, message = "Resolution note must not exceed 1000 characters")
    private String resolutionNote;
}
