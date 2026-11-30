package com.smartshop.modules.payment;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.payment.service.VnPaySigner;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VnPaySignerTest {

    private final VnPaySigner signer = new VnPaySigner();
    private final String secret = "TESTVNPAYHASHSECRETKEYFORHMACSHA512SIGNINGONLY";

    @Test
    void shouldSignAndVerifyParamsIncludingVietnameseSpacesAndSpecialChars() {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", "TESTTMN");
        params.put("vnp_Amount", "25000000");
        params.put("vnp_TxnRef", "VNP20261201TEST01");
        params.put("vnp_OrderInfo", "Thanh toán đơn hàng #ORD-123 (Hồ Chí Minh) & voucher 10%");
        params.put("vnp_Locale", "vn");
        params.put("vnp_SecureHash", "MUST_BE_EXCLUDED");
        params.put("vnp_SecureHashType", "HMACSHA512");

        String url = signer.buildPaymentUrl("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html", params, secret);
        assertThat(url).startsWith("https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?");
        assertThat(url).contains("vnp_SecureHash=");
        assertThat(url).doesNotContain("MUST_BE_EXCLUDED");
        assertThat(url).doesNotContain("vnp_SecureHashType");

        String secureHash = url.substring(url.indexOf("vnp_SecureHash=") + "vnp_SecureHash=".length());
        assertThat(secureHash).hasSize(128);
        assertThat(signer.verifySignature(params, secureHash, secret)).isTrue();
        assertThat(signer.verifySignature(params, secureHash + "0", secret)).isFalse();

        params.put("vnp_Amount", "100");
        assertThat(signer.verifySignature(params, secureHash, secret)).isFalse();
    }

    @Test
    void shouldConvertAmountToMinorUnitsExactlyAndRejectInvalidAmounts() {
        assertThat(signer.toVnpAmount(new BigDecimal("250000.00"))).isEqualTo(25000000L);
        assertThat(signer.toVnpAmount(new BigDecimal("19999.50"))).isEqualTo(1999950L);

        assertThatThrownBy(() -> signer.toVnpAmount(BigDecimal.ZERO))
            .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> signer.toVnpAmount(new BigDecimal("-100.00")))
            .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> signer.toVnpAmount(new BigDecimal("100.123")))
            .isInstanceOf(BusinessException.class);
    }
}
