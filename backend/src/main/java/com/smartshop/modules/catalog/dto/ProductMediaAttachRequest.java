package com.smartshop.modules.catalog.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductMediaAttachRequest {

    @NotEmpty(message = "At least one mediaId is required")
    @Size(max = 10, message = "Maximum 10 mediaIds allowed per request")
    private List<Long> mediaIds;

    private Long primaryMediaId;
}
