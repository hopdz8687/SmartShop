package com.smartshop.modules.voucher.repository;

import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VoucherUsageRepository extends JpaRepository<VoucherUsage, Long> {

    long countByVoucherIdAndUserIdAndStatus(Long voucherId, Long userId, VoucherUsageStatus status);

    List<VoucherUsage> findByOrderId(Long orderId);

    List<VoucherUsage> findBySellerOrderId(Long sellerOrderId);
}
