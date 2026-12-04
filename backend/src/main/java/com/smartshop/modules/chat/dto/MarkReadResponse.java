package com.smartshop.modules.chat.dto;

import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@Builder
public class MarkReadResponse {

    private Long conversationId;
    private int markedCount;
    private LocalDateTime readAt;
}
