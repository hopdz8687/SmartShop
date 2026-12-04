package com.smartshop.modules.chat.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class UnreadCountResponse {

    private long totalUnreadCount;
}
