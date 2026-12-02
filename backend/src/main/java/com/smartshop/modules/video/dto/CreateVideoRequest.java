package com.smartshop.modules.video.dto;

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
public class CreateVideoRequest {

    @NotNull(message = "Media ID is required")
    private Long mediaId;

    @Size(max = 2000, message = "Caption must not exceed 2000 characters")
    private String caption;

    private Long productId;
}
