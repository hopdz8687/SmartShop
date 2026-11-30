package com.smartshop.modules.payment.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.vnpay")
@Getter
@Setter
public class VnPayProperties {

    private String tmnCode = "";
    private String hashSecret = "";
    private String payUrl = "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html";
    private String returnUrl = "http://localhost:5173/payment/vnpay-return";
    private String version = "2.1.0";
    private String command = "pay";
    private String currCode = "VND";
    private String locale = "vn";
    private String orderType = "other";
    private long transactionExpireMinutes = 15L;
    private long orderExpireMinutes = 30L;

    public boolean isConfigured() {
        return tmnCode != null && !tmnCode.isBlank()
            && hashSecret != null && !hashSecret.isBlank()
            && payUrl != null && !payUrl.isBlank()
            && returnUrl != null && !returnUrl.isBlank();
    }
}
