package com.smartshop.modules.voucher;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.service.VoucherService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VoucherServiceUnitTest {

    private VoucherService voucherService;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        voucherService = new VoucherService(null, null, null);
        now = LocalDateTime.now();
    }

    @Test
    void shouldCalculateFixedAndPercentageDiscountsWithHalfUpAndBaseCap() {
        Voucher fixed = Voucher.builder()
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("50000.00"))
            .build();

        assertThat(voucherService.calculateDiscount(fixed, new BigDecimal("120000")))
            .isEqualByComparingTo("50000.00");
        assertThat(voucherService.calculateDiscount(fixed, new BigDecimal("25000")))
            .isEqualByComparingTo("25000.00");

        Voucher pctWithCap = Voucher.builder()
            .discountType(VoucherDiscountType.PERCENTAGE)
            .discountValue(new BigDecimal("15.50"))
            .maxDiscountAmount(new BigDecimal("30000.00"))
            .build();

        // 15.50% of 100,001 = 15,500.155 -> HALF_UP = 15,500.16
        assertThat(voucherService.calculateDiscount(pctWithCap, new BigDecimal("100001")))
            .isEqualByComparingTo("15500.16");

        // 15.50% of 500,000 = 77,500 -> capped at 30,000.00
        assertThat(voucherService.calculateDiscount(pctWithCap, new BigDecimal("500000")))
            .isEqualByComparingTo("30000.00");
    }

    @Test
    void shouldValidateEligibilityConditions() {
        Store activeStore = Store.builder().id(10L).status(StoreStatus.ACTIVE).build();
        Voucher validVoucher = Voucher.builder()
            .code("SHOP10")
            .scopeType(VoucherScopeType.STORE)
            .store(activeStore)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("10000"))
            .minOrderAmount(new BigDecimal("100000"))
            .usageLimit(5)
            .usedCount(2)
            .usageLimitPerUser(1)
            .startAt(now.minusDays(1))
            .endAt(now.plusDays(1))
            .status(VoucherStatus.ACTIVE)
            .build();

        voucherService.validateVoucherEligibility(validVoucher, 10L, new BigDecimal("150000"), 0, now);

        assertThatThrownBy(() ->
            voucherService.validateVoucherEligibility(validVoucher, 99L, new BigDecimal("150000"), 0, now)
        ).isInstanceOf(BusinessException.class)
            .hasMessageContaining("does not belong to the target store");

        assertThatThrownBy(() ->
            voucherService.validateVoucherEligibility(validVoucher, 10L, new BigDecimal("50000"), 0, now)
        ).isInstanceOf(BusinessException.class)
            .hasMessageContaining("minimum requirement");

        assertThatThrownBy(() ->
            voucherService.validateVoucherEligibility(validVoucher, 10L, new BigDecimal("150000"), 1, now)
        ).isInstanceOf(BusinessException.class)
            .hasMessageContaining("usage limit for this voucher");
    }
}
