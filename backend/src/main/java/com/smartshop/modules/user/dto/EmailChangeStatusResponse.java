package com.smartshop.modules.user.dto;

import com.smartshop.modules.user.entity.EmailChangeRequest;
import com.smartshop.modules.user.entity.EmailChangeStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EmailChangeStatusResponse {

    private boolean hasPendingRequest;
    private String newEmail;
    private EmailChangeStatus status;
    private LocalDateTime expiresAt;
    private LocalDateTime createdAt;

    public static EmailChangeStatusResponse empty() {
        return EmailChangeStatusResponse.builder()
            .hasPendingRequest(false)
            .build();
    }

    public static EmailChangeStatusResponse fromPending(EmailChangeRequest request) {
        return EmailChangeStatusResponse.builder()
            .hasPendingRequest(true)
            .newEmail(request.getNewEmail())
            .status(request.getStatus())
            .expiresAt(request.getExpiresAt())
            .createdAt(request.getCreatedAt())
            .build();
    }
}
