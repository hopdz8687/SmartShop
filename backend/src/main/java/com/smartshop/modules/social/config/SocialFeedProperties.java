package com.smartshop.modules.social.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.social.feed")
@Getter
@Setter
public class SocialFeedProperties {

    private double weightReaction = 1.0;
    private double weightComment = 2.0;
    private double weightShare = 1.5;
    private double gravityAlpha = 1.5;
    private int rankedWindowDays = 30;
}
