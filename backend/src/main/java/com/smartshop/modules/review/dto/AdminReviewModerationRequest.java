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
public class AdminReviewModerationRequest {

    @NotBlank(message = "Action is required")
    @Pattern(regexp = "HIDE|UNHIDE", message = "Action must be HIDE or UNHIDE")
    private String action;

    @Size(max = 1000, message = "Reason must not exceed 1000 characters")
    private String reason;
}
