package com.smartshop.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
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
public class GoogleCallbackRequest {

    @NotBlank(message = "Authorization code is required")
    @Size(max = 2048, message = "Authorization code is too long")
    private String code;

    @NotBlank(message = "OAuth state is required")
    @Size(max = 2048, message = "OAuth state is too long")
    private String state;
}
