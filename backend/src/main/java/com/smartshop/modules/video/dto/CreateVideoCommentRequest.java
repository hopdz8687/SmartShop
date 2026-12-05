package com.smartshop.modules.video.dto;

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
public class CreateVideoCommentRequest {

    @Size(max = 1000, message = "Comment content must not exceed 1000 characters")
    private String content;

    private Long parentCommentId;

    private Long mediaId;
}
