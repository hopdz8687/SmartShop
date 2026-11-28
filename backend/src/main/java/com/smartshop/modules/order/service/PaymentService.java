package com.smartshop.modules.order.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.dto.MarkPaymentPaidRequest;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class PaymentService {

    private static final int MAX_COLLECTED_BY_LENGTH = 150;

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;

    public PaymentService(PaymentRepository paymentRepository, UserRepository userRepository) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public PaymentResponse markCodPaymentPaid(
        Long paymentId,
        Long adminUserId,
        MarkPaymentPaidRequest request
    ) {
        Payment payment = paymentRepository.findWithSellerOrderById(paymentId)
            .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Payment not found"));

        if (payment.getPaymentStatus() == PaymentStatus.PAID) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "PAYMENT_ALREADY_PAID",
                "COD payment has already been marked as PAID"
            );
        }
        if (payment.getPaymentStatus() != PaymentStatus.PENDING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_PAYMENT_STATE",
                "Only PENDING COD payments can be marked as PAID"
            );
        }
        if (payment.getSellerOrder().getStatus() != SellerOrderStatus.DELIVERED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_NOT_DELIVERED",
                "Seller order must be DELIVERED before confirming COD payment"
            );
        }

        User admin = userRepository.findById(adminUserId)
            .orElseThrow(() -> new ResourceNotFoundException("USER_NOT_FOUND", "Admin user not found"));
        String collectedBy = admin.getFullName();
        if (collectedBy != null && collectedBy.length() > MAX_COLLECTED_BY_LENGTH) {
            collectedBy = collectedBy.substring(0, MAX_COLLECTED_BY_LENGTH);
        }

        String note = request != null && request.getNote() != null && !request.getNote().trim().isEmpty()
            ? request.getNote().trim()
            : null;

        LocalDateTime now = LocalDateTime.now();
        int updated = paymentRepository.markPaidIfPendingAndDelivered(paymentId, now, collectedBy, note);
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_PAYMENT_STATE",
                "Payment could not be marked as PAID from its current state"
            );
        }

        Payment reloaded = paymentRepository.findWithSellerOrderById(paymentId)
            .orElseThrow(() -> new ResourceNotFoundException("PAYMENT_NOT_FOUND", "Payment not found"));
        return PaymentResponse.from(reloaded);
    }
}
