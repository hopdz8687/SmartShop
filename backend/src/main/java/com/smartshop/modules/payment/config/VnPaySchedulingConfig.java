package com.smartshop.modules.payment.config;

import com.smartshop.modules.payment.service.VnPayService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
public class VnPaySchedulingConfig {

    @Bean
    public Clock vnpayClock() {
        return Clock.system(VnPayService.APP_ZONE);
    }

    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(
        name = "app.vnpay.expiration-job.enabled",
        havingValue = "true",
        matchIfMissing = true
    )
    static class SchedulingActivationConfig {
    }
}
