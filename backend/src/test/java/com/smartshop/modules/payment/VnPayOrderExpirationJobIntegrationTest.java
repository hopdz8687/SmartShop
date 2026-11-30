package com.smartshop.modules.payment;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.order.service.OrderService;
import com.smartshop.modules.payment.config.VnPayProperties;
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.job.VnPayOrderExpirationJob;
import com.smartshop.modules.payment.repository.PaymentTransactionItemRepository;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
import com.smartshop.modules.payment.service.VnPayService;
import com.smartshop.modules.payment.service.VnPaySigner;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
import com.smartshop.modules.voucher.repository.VoucherUsageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class VnPayOrderExpirationJobIntegrationTest {

    @Autowired private VnPayOrderExpirationJob orderExpirationJob;
    @Autowired private VnPayService vnPayService;
    @Autowired private OrderService orderService;
    @Autowired private VnPayProperties vnPayProperties;
    @Autowired private VnPaySigner vnPaySigner;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentTransactionRepository transactionRepository;
    @Autowired private PaymentTransactionItemRepository transactionItemRepository;
    @Autowired private VoucherRepository voucherRepository;
    @Autowired private VoucherUsageRepository voucherUsageRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void shouldCancelExpiredUnpaidVnPayOrderRestoreStockAndReleaseStoreAndPlatformVouchersIdempotently() {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock clock = Clock.fixed(now.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        // Multi-store order created 31m ago, with 1 expired tx (FAILED), 1 STORE voucher, 1 PLATFORM voucher
        RichOrderFixture f = createRichOrderFixture(
            now.minusMinutes(31),
            PaymentMethod.VNPAY,
            PaymentTransactionStatus.FAILED,
            ReconciliationOutcome.NONE,
            now.minusMinutes(16),
            true,
            true
        );

        // Also create a COD order 40m ago -> must NEVER be touched
        RichOrderFixture codOrder = createRichOrderFixture(
            now.minusMinutes(40),
            PaymentMethod.COD,
            null,
            null,
            null,
            false,
            false
        );

        // Also create a VNPay order 29m ago (not expired yet) -> must NEVER be touched
        RichOrderFixture notExpiredOrder = createRichOrderFixture(
            now.minusMinutes(29),
            PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED,
            ReconciliationOutcome.NONE,
            now.minusMinutes(14),
            false,
            false
        );

        int cancelled1 = orderExpirationJob.expireUnpaidOrders(clock);
        assertThat(cancelled1).isEqualTo(2); // 2 SellerOrders of f

        // Verify f cancelled & stock + vouchers restored
        assertThat(sellerOrderRepository.findById(f.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(sellerOrderRepository.findById(f.so2().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(orderRepository.findById(f.order().getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.CANCELLED);
        assertThat(paymentRepository.findById(f.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.CANCELLED);
        assertThat(paymentRepository.findById(f.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.CANCELLED);

        assertThat(variantRepository.findById(f.v1().getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(variantRepository.findById(f.v2().getId()).orElseThrow().getStockQuantity()).isEqualTo(10);

        assertThat(voucherUsageRepository.findById(f.storeUsage().getId()).orElseThrow().getStatus())
            .isEqualTo(VoucherUsageStatus.RELEASED);
        assertThat(voucherUsageRepository.findById(f.platformUsage().getId()).orElseThrow().getStatus())
            .isEqualTo(VoucherUsageStatus.RELEASED);
        assertThat(voucherRepository.findById(f.storeVoucher().getId()).orElseThrow().getUsedCount()).isEqualTo(0);
        assertThat(voucherRepository.findById(f.platformVoucher().getId()).orElseThrow().getUsedCount()).isEqualTo(0);

        // COD & not-yet-expired VNPay orders untouched
        assertThat(sellerOrderRepository.findById(codOrder.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(notExpiredOrder.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);

        // Run job a second time -> 0 cancelled, stock & usedCount NOT modified twice
        int cancelled2 = orderExpirationJob.expireUnpaidOrders(clock);
        assertThat(cancelled2).isZero();
        assertThat(variantRepository.findById(f.v1().getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(voucherRepository.findById(f.storeVoucher().getId()).orElseThrow().getUsedCount()).isEqualTo(0);
        assertThat(voucherRepository.findById(f.platformVoucher().getId()).orElseThrow().getUsedCount()).isEqualTo(0);
    }

    @Test
    void shouldBlockCancellationForSucceededReconciliationRequiredSettledManuallyActivePendingAndPaid() {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock clock = Clock.fixed(now.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        RichOrderFixture succeeded = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.SUCCEEDED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        );
        RichOrderFixture reconReq = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.RECONCILIATION_REQUIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        );
        RichOrderFixture settledManually = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.RECONCILED, ReconciliationOutcome.SETTLED_MANUALLY, now.minusMinutes(20), false, false
        );
        // Active PENDING transaction whose expiresAt is STILL in the future -> must block cancellation
        RichOrderFixture activePending = createRichOrderFixture(
            now.minusMinutes(31), PaymentMethod.VNPAY,
            PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, now.plusMinutes(5), false, false
        );
        // PAID payment with no tx (defensive check) -> must block cancellation
        RichOrderFixture paidPayment = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        );
        paidPayment.p1().setPaymentStatus(PaymentStatus.PAID);
        paymentRepository.saveAndFlush(paidPayment.p1());

        int cancelled = orderExpirationJob.expireUnpaidOrders(clock);
        assertThat(cancelled).isZero();

        assertThat(sellerOrderRepository.findById(succeeded.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(reconReq.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(settledManually.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(activePending.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(paidPayment.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(paymentRepository.findById(paidPayment.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PAID);
    }

    @Test
    void shouldAllowCancellationAfterRefundedOrDuplicateReconciliationAndHandleExpiredPendingWithLateIpn() {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock clock = Clock.fixed(now.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        RichOrderFixture refunded = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.RECONCILED, ReconciliationOutcome.REFUNDED_TO_CUSTOMER, now.minusMinutes(20), false, false
        );
        RichOrderFixture duplicate = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.RECONCILED, ReconciliationOutcome.DUPLICATE_OR_INVALID, now.minusMinutes(20), false, false
        );
        // Expired PENDING transaction (expiresAt <= now) -> Job closes PENDING -> EXPIRED, cancels SellerOrders,
        // and late 00/00 IPN goes to RECONCILIATION_REQUIRED without marking Payment PAID
        RichOrderFixture expiredPending = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        );

        int cancelled = orderExpirationJob.expireUnpaidOrders(clock);
        assertThat(cancelled).isEqualTo(6);

        assertThat(sellerOrderRepository.findById(refunded.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(sellerOrderRepository.findById(duplicate.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(sellerOrderRepository.findById(expiredPending.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(transactionRepository.findById(expiredPending.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.EXPIRED);

        // Late IPN for expiredPending -> must go to RECONCILIATION_REQUIRED, Payment remains CANCELLED
        Map<String, String> lateIpn = new TreeMap<>();
        lateIpn.put("vnp_Amount", "20000000");
        lateIpn.put("vnp_BankCode", "NCB");
        lateIpn.put("vnp_OrderInfo", "Thanh toan don hang");
        lateIpn.put("vnp_ResponseCode", "00");
        lateIpn.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        lateIpn.put("vnp_TransactionNo", "14099999");
        lateIpn.put("vnp_TransactionStatus", "00");
        lateIpn.put("vnp_TxnRef", expiredPending.tx().getTxnRef());
        lateIpn.put("vnp_SecureHash", vnPaySigner.sign(lateIpn, vnPayProperties.getHashSecret()));

        assertThat(vnPayService.handleIpn(lateIpn).rspCode()).isEqualTo("00");
        assertThat(transactionRepository.findById(expiredPending.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(paymentRepository.findById(expiredPending.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.CANCELLED);
    }

    @Test
    void shouldCancelOnlyPendingSellerOrderAndNotReleasePlatformVoucherIfOtherSellerOrderNotCancelled() {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock clock = Clock.fixed(now.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        // Case A: so1 already CANCELLED, so2 PENDING -> only so2 cancelled, stock of v1 NOT restored again,
        // parent Order becomes CANCELLED -> PLATFORM voucher released
        RichOrderFixture partialCancelled = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, true
        );
        partialCancelled.so1().setStatus(SellerOrderStatus.CANCELLED);
        sellerOrderRepository.saveAndFlush(partialCancelled.so1());
        partialCancelled.p1().setPaymentStatus(PaymentStatus.CANCELLED);
        paymentRepository.saveAndFlush(partialCancelled.p1());

        // Case B: so1 CONFIRMED (e.g. non-cancellable active state), so2 PENDING -> only so2 cancelled,
        // parent Order stays CONFIRMED -> PLATFORM voucher MUST NOT be released
        RichOrderFixture partialConfirmed = createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, true
        );
        partialConfirmed.so1().setStatus(SellerOrderStatus.CONFIRMED);
        sellerOrderRepository.saveAndFlush(partialConfirmed.so1());

        int cancelled = orderExpirationJob.expireUnpaidOrders(clock);
        assertThat(cancelled).isEqualTo(2); // so2 of partialCancelled + so2 of partialConfirmed

        // partialCancelled: v1 unchanged (8), v2 restored (+2 -> 10), parent CANCELLED, platform voucher RELEASED
        assertThat(variantRepository.findById(partialCancelled.v1().getId()).orElseThrow().getStockQuantity()).isEqualTo(8);
        assertThat(variantRepository.findById(partialCancelled.v2().getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(orderRepository.findById(partialCancelled.order().getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.CANCELLED);
        assertThat(voucherUsageRepository.findById(partialCancelled.platformUsage().getId()).orElseThrow().getStatus())
            .isEqualTo(VoucherUsageStatus.RELEASED);

        // partialConfirmed: so2 CANCELLED, parent stays CONFIRMED, platform voucher stays APPLIED
        assertThat(sellerOrderRepository.findById(partialConfirmed.so2().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.CANCELLED);
        assertThat(orderRepository.findById(partialConfirmed.order().getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.PROCESSING);
        assertThat(voucherUsageRepository.findById(partialConfirmed.platformUsage().getId()).orElseThrow().getStatus())
            .isEqualTo(VoucherUsageStatus.APPLIED);
        assertThat(voucherRepository.findById(partialConfirmed.platformVoucher().getId()).orElseThrow().getUsedCount())
            .isEqualTo(1);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldHandleConcurrentWorkersAndIsolateBatchFailures() throws Exception {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock clock = Clock.fixed(now.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        // 1. Concurrent workers on the same expired Order -> stock & voucher restored ONCE
        RichOrderFixture concurrentFixture = transactionTemplate.execute(status -> createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), true, true
        ));

        // 2. Batch isolation: badOrder throws RuntimeException, goodOrder still succeeds
        RichOrderFixture badOrder = transactionTemplate.execute(status -> createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        ));
        RichOrderFixture goodOrder = transactionTemplate.execute(status -> createRichOrderFixture(
            now.minusMinutes(35), PaymentMethod.VNPAY,
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE, now.minusMinutes(20), false, false
        ));

        try {
            OrderService failingWrapper = mock(OrderService.class);
            when(failingWrapper.cancelExpiredUnpaidSellerOrders(any(), any(), any())).thenAnswer(inv -> {
                Long id = inv.getArgument(0);
                if (id.equals(badOrder.order().getId())) {
                    throw new RuntimeException("Simulated DB failure for badOrder");
                }
                return orderService.cancelExpiredUnpaidSellerOrders(id, inv.getArgument(1), inv.getArgument(2));
            });

            VnPayOrderExpirationJob isolatedJob = new VnPayOrderExpirationJob(
                orderRepository,
                sellerOrderRepository,
                paymentRepository,
                transactionRepository,
                failingWrapper,
                vnPayProperties,
                transactionTemplate,
                clock,
                true,
                100
            );

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);

            Callable<Integer> worker = () -> {
                ready.countDown();
                start.await();
                return isolatedJob.expireUnpaidOrders(clock);
            };

            Future<Integer> r1 = pool.submit(worker);
            Future<Integer> r2 = pool.submit(worker);
            ready.await();
            start.countDown();

            int totalCancelled = r1.get() + r2.get();
            pool.shutdown();

            // concurrentFixture (2) + goodOrder (2) = 4; badOrder rolled back cleanly
            assertThat(totalCancelled).isEqualTo(4);
            assertThat(variantRepository.findById(concurrentFixture.v1().getId()).orElseThrow().getStockQuantity())
                .isEqualTo(10);
            assertThat(voucherRepository.findById(concurrentFixture.storeVoucher().getId()).orElseThrow().getUsedCount())
                .isEqualTo(0);
            assertThat(voucherRepository.findById(concurrentFixture.platformVoucher().getId()).orElseThrow().getUsedCount())
                .isEqualTo(0);

            assertThat(sellerOrderRepository.findById(goodOrder.so1().getId()).orElseThrow().getStatus())
                .isEqualTo(SellerOrderStatus.CANCELLED);
            assertThat(sellerOrderRepository.findById(badOrder.so1().getId()).orElseThrow().getStatus())
                .isEqualTo(SellerOrderStatus.PENDING);
        } finally {
            cleanupFixture(concurrentFixture);
            cleanupFixture(badOrder);
            cleanupFixture(goodOrder);
        }
    }

    private void cleanupFixture(RichOrderFixture f) {
        transactionTemplate.executeWithoutResult(status -> {
            if (f.storeUsage() != null) voucherUsageRepository.deleteById(f.storeUsage().getId());
            if (f.platformUsage() != null) voucherUsageRepository.deleteById(f.platformUsage().getId());
            if (f.storeVoucher() != null) voucherRepository.deleteById(f.storeVoucher().getId());
            if (f.platformVoucher() != null) voucherRepository.deleteById(f.platformVoucher().getId());
            if (f.tx() != null) {
                transactionItemRepository.deleteAll(transactionItemRepository.findByTransactionIdOrderByIdAsc(f.tx().getId()));
                transactionRepository.deleteById(f.tx().getId());
            }
            orderItemRepository.deleteAll(orderItemRepository.findBySellerOrderIdOrderByIdAsc(f.so1().getId()));
            orderItemRepository.deleteAll(orderItemRepository.findBySellerOrderIdOrderByIdAsc(f.so2().getId()));
            paymentRepository.deleteById(f.p1().getId());
            paymentRepository.deleteById(f.p2().getId());
            sellerOrderRepository.deleteById(f.so1().getId());
            sellerOrderRepository.deleteById(f.so2().getId());
            orderRepository.deleteById(f.order().getId());
        });
    }

    private RichOrderFixture createRichOrderFixture(
        LocalDateTime orderCreatedAt,
        PaymentMethod paymentMethod,
        PaymentTransactionStatus txStatus,
        ReconciliationOutcome outcome,
        LocalDateTime txExpiresAt,
        boolean withStoreVoucher,
        boolean withPlatformVoucher
    ) {
        User customer = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");
        Store store1 = createStore(seller1);
        Store store2 = createStore(seller2);

        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat-" + UUID.randomUUID().toString().substring(0, 6))
            .slug("cat-" + UUID.randomUUID().toString().substring(0, 6))
            .status(CategoryStatus.ACTIVE)
            .build());
        Product prod1 = createProduct(store1, cat);
        Product prod2 = createProduct(store2, cat);
        // Stock starts at 8 (simulating 2 units already deducted at checkout)
        ProductVariant v1 = createVariant(prod1, new BigDecimal("50000.00"), 8);
        ProductVariant v2 = createVariant(prod2, new BigDecimal("50000.00"), 8);

        BigDecimal soTotal = new BigDecimal("100000.00");
        BigDecimal orderTotal = new BigDecimal("200000.00");

        Order order = orderRepository.saveAndFlush(Order.builder()
            .orderCode("ORD-EXP-" + UUID.randomUUID().toString().substring(0, 8))
            .user(customer)
            .recipientName("Exp Buyer")
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Test St")
            .subtotal(orderTotal)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(orderTotal)
            .orderStatus(OrderStatus.PENDING)
            .createdAt(orderCreatedAt)
            .build());

        SellerOrder so1 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO1-EXP-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order).store(store1)
            .subtotal(soTotal).shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2)).totalAmount(soTotal)
            .status(SellerOrderStatus.PENDING)
            .build());

        SellerOrder so2 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO2-EXP-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order).store(store2)
            .subtotal(soTotal).shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2)).totalAmount(soTotal)
            .status(SellerOrderStatus.PENDING)
            .build());

        createOrderItem(so1, v1, 2);
        createOrderItem(so2, v2, 2);

        Payment p1 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so1).paymentMethod(paymentMethod).amount(soTotal).paymentStatus(PaymentStatus.PENDING).build());
        Payment p2 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so2).paymentMethod(paymentMethod).amount(soTotal).paymentStatus(PaymentStatus.PENDING).build());

        PaymentTransaction tx = null;
        if (txStatus != null) {
            tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
                .order(order)
                .user(customer)
                .txnRef("VNPEXP" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase())
                .provider(PaymentProvider.VNPAY)
                .amount(orderTotal)
                .status(txStatus)
                .reconciliationOutcome(outcome)
                .expiresAt(txExpiresAt)
                .build());
            transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
                .transaction(tx).sellerOrder(so1).payment(p1).allocatedAmount(soTotal).build());
            transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
                .transaction(tx).sellerOrder(so2).payment(p2).allocatedAmount(soTotal).build());
        }

        Voucher storeVoucher = null;
        VoucherUsage storeUsage = null;
        if (withStoreVoucher) {
            storeVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("STV-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Store Voucher")
                .scopeType(VoucherScopeType.STORE)
                .store(store1)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000.00"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(orderCreatedAt.minusDays(1))
                .endAt(orderCreatedAt.plusDays(7))
                .usedCount(1)
                .status(VoucherStatus.ACTIVE)
                .createdByUser(seller1)
                .build());
            storeUsage = voucherUsageRepository.saveAndFlush(VoucherUsage.builder()
                .voucher(storeVoucher)
                .user(customer)
                .order(order)
                .sellerOrder(so1)
                .voucherCode(storeVoucher.getCode())
                .discountAmount(new BigDecimal("10000.00"))
                .status(VoucherUsageStatus.APPLIED)
                .build());
        }

        Voucher platformVoucher = null;
        VoucherUsage platformUsage = null;
        if (withPlatformVoucher) {
            platformVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("PLV-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Platform Voucher")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("15000.00"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(orderCreatedAt.minusDays(1))
                .endAt(orderCreatedAt.plusDays(7))
                .usedCount(1)
                .status(VoucherStatus.ACTIVE)
                .createdByUser(seller1)
                .build());
            platformUsage = voucherUsageRepository.saveAndFlush(VoucherUsage.builder()
                .voucher(platformVoucher)
                .user(customer)
                .order(order)
                .sellerOrder(null)
                .voucherCode(platformVoucher.getCode())
                .discountAmount(new BigDecimal("15000.00"))
                .status(VoucherUsageStatus.APPLIED)
                .build());
        }

        return new RichOrderFixture(
            customer, order, so1, so2, p1, p2, v1, v2, tx,
            storeVoucher, storeUsage, platformVoucher, platformUsage
        );
    }

    private User createUser(String roleName) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
            .email("vnpay-exp-" + roleName.toLowerCase() + "-" + suffix + "@test.com")
            .passwordHash(passwordEncoder.encode("Secret123!"))
            .fullName("Exp " + roleName)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName)
            .orElseThrow(() -> new IllegalStateException("Missing role " + roleName));
        userRoleRepository.saveAndFlush(UserRole.builder().user(user).role(role).build());
        return user;
    }

    private Store createStore(User seller) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller).storeName("Exp Store " + suffix).slug("exp-store-" + suffix).status(StoreStatus.ACTIVE).build());
    }

    private Product createProduct(Store store, Category category) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return productRepository.saveAndFlush(Product.builder()
            .store(store).category(category).name("Exp Product " + suffix).slug("exp-prod-" + suffix)
            .status(ProductStatus.ACTIVE).build());
    }

    private ProductVariant createVariant(Product product, BigDecimal price, int stock) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product).variantName("Default").sku("SKU-EXP-" + suffix).price(price)
            .stockQuantity(stock).isDefault(true).status(VariantStatus.ACTIVE).build());
    }

    private void createOrderItem(SellerOrder so, ProductVariant variant, int qty) {
        orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(so)
            .variant(variant)
            .productName(variant.getProduct().getName())
            .variantDescription(variant.getVariantName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(qty)
            .subtotal(variant.getPrice().multiply(BigDecimal.valueOf(qty)))
            .build());
    }

    private record RichOrderFixture(
        User customer,
        Order order,
        SellerOrder so1,
        SellerOrder so2,
        Payment p1,
        Payment p2,
        ProductVariant v1,
        ProductVariant v2,
        PaymentTransaction tx,
        Voucher storeVoucher,
        VoucherUsage storeUsage,
        Voucher platformVoucher,
        VoucherUsage platformUsage
    ) {}
}
