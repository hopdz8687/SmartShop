package com.smartshop.modules.payment.service;

import com.smartshop.common.exception.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.TreeMap;

@Component
public class VnPaySigner {

    private static final String HMAC_SHA512 = "HmacSHA512";

    public long toVnpAmount(BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PAYMENT_AMOUNT",
                "Payment amount must be greater than zero"
            );
        }
        try {
            return amount.multiply(BigDecimal.valueOf(100)).longValueExact();
        } catch (ArithmeticException ex) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "INVALID_PAYMENT_AMOUNT",
                "Payment amount cannot be converted accurately to VNPay minor units"
            );
        }
    }

    public String buildPaymentUrl(String payUrl, Map<String, String> params, String hashSecret) {
        String queryData = buildCanonicalQuery(params);
        String secureHash = hmacSha512(hashSecret, queryData);
        return payUrl + "?" + queryData + "&vnp_SecureHash=" + secureHash;
    }

    public String sign(Map<String, String> params, String hashSecret) {
        String queryData = buildCanonicalQuery(params);
        return hmacSha512(hashSecret, queryData);
    }

    public boolean verifySignature(Map<String, String> params, String receivedHash, String hashSecret) {
        if (receivedHash == null || receivedHash.isBlank() || hashSecret == null || hashSecret.isBlank()) {
            return false;
        }
        String expected = sign(params, hashSecret);
        byte[] expectedBytes = expected.toLowerCase().getBytes(StandardCharsets.UTF_8);
        byte[] actualBytes = receivedHash.trim().toLowerCase().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(expectedBytes, actualBytes);
    }

    public String buildCanonicalQuery(Map<String, String> params) {
        TreeMap<String, String> sorted = new TreeMap<>();
        if (params != null) {
            for (Map.Entry<String, String> entry : params.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                if (key == null || value == null || value.isEmpty()) {
                    continue;
                }
                if ("vnp_SecureHash".equals(key) || "vnp_SecureHashType".equals(key)) {
                    continue;
                }
                sorted.put(key, value);
            }
        }

        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sorted.entrySet()) {
            if (sb.length() > 0) {
                sb.append('&');
            }
            sb.append(URLEncoder.encode(entry.getKey(), StandardCharsets.UTF_8));
            sb.append('=');
            sb.append(URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8));
        }
        return sb.toString();
    }

    public String hmacSha512(String secret, String data) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("VNPay hashSecret must not be blank");
        }
        try {
            Mac hmac = Mac.getInstance(HMAC_SHA512);
            SecretKeySpec secretKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_SHA512);
            hmac.init(secretKey);
            byte[] bytes = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                hex.append(String.format("%02x", b & 0xff));
            }
            return hex.toString();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to compute HMAC-SHA512 signature", ex);
        }
    }
}
