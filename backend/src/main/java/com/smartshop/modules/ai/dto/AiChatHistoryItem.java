package com.smartshop.modules.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AiChatHistoryItem {

    @NotBlank(message = "History role is required")
    @Pattern(regexp = "^(?i)(user|assistant)$", message = "History role must be user or assistant")
    private String role;

    @NotBlank(message = "History content is required")
    @Size(max = 1000, message = "History content must not exceed 1000 characters")
    private String content;
}
