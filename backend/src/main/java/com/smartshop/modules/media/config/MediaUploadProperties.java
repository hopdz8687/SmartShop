package com.smartshop.modules.media.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.media.upload")
@Getter
@Setter
public class MediaUploadProperties {

    private long maxImageBytes = 5_242_880L;
    private long maxVideoBytes = 52_428_800L;
    private int uploadingTtlMinutes = 15;
    private int uploadingGraceMinutes = 2;
    private int pendingAttachTtlHours = 24;
    private int userTempMaxFiles = 20;
    private long userTempMaxBytes = 157_286_400L;
}
