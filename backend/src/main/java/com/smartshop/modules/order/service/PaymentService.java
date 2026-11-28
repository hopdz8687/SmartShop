package com.smartshop.modules.order.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.dto.AdminPendingCodPaymentResponse;
import com.smartshop.modules.order.dto.MarkPaymentPaidRequest;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class PaymentService {

    private static final int MAX_COLLECTED_BY_LENGTH = 150;

    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final ShipmentRepository shipmentRepository;

    public PaymentService(
        PaymentRepository paymentRepository,
        UserRepository userRepository,
        ShipmentRepository shipmentRepository
    ) {
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.shipmentRepository = shipmentRepository;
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

    @Transactional(readOnly = true)
    public Page<AdminPendingCodPaymentResponse> getPendingCodPayments(String keyword, Pageable pageable) {
        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "createdAt", "id"))
            : pageable;
        String normalizedKeyword = keyword != null && !keyword.trim().isEmpty() ? keyword.trim() : null;

        Page<Payment> payments = paymentRepository.findPendingCodPayments(normalizedKeyword, effectivePageable);
        if (payments.isEmpty()) {
            return payments.map(p -> AdminPendingCodPaymentResponse.from(p, p.getSellerOrder().getUpdatedAt()));
        }

        List<Long> sellerOrderIds = payments.getContent().stream()
            .map(p -> p.getSellerOrder().getId())
            .toList();
        Map<Long, LocalDateTime> deliveredAtBySellerOrderId = shipmentRepository.findBySellerOrderIdIn(sellerOrderIds)
            .stream()
            .filter(s -> s.getDeliveredAt() != null)
            .collect(Collectors.toMap(
                s -> s.getSellerOrder().getId(),
                Shipment::getDeliveredAt,
                (a, b) -> a
            ));

        return payments.map(p -> AdminPendingCodPaymentResponse.from(
            p,
            deliveredAtBySellerOrderId.getOrDefault(p.getSellerOrder().getId(), p.getSellerOrder().getUpdatedAt())
        ));
    }
}
