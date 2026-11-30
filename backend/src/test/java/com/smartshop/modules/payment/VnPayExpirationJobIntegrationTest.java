package com.smartshop.modules.payment;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.payment.config.VnPayProperties;
import com.smartshop.modules.payment.dto.VnPayCreatePaymentRequest;
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.job.VnPayTransactionExpirationJob;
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
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class VnPayExpirationJobIntegrationTest {

    @Autowired private VnPayTransactionExpirationJob expirationJob;
    @Autowired private VnPayService vnPayService;
    @Autowired private VnPayProperties vnPayProperties;
    @Autowired private VnPaySigner vnPaySigner;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private PaymentTransactionRepository transactionRepository;
    @Autowired private PaymentTransactionItemRepository transactionItemRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Test
    void shouldExpirePastAndBoundaryPendingTransactionsAndPreserveFutureAndNonPendingAndRelatedEntities() {
        LocalDateTime fixedNow = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);
        Clock fixedClock = Clock.fixed(fixedNow.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);

        // 1. Expired in past -> EXPIRED
        Fixture past1 = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, fixedNow.minusMinutes(1));
        Fixture past2 = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, fixedNow.minusSeconds(5));
        // 2. Boundary expiresAt == now -> EXPIRED (<= now)
        Fixture boundary = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, fixedNow);
        // 3. Future -> stays PENDING
        Fixture future = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, fixedNow.plusMinutes(5));
        // 4. Non-pending statuses with past expiresAt -> must NOT change
        Fixture succeeded = createFixture(PaymentTransactionStatus.SUCCEEDED, ReconciliationOutcome.NONE, fixedNow.minusMinutes(10));
        Fixture failed = createFixture(PaymentTransactionStatus.FAILED, ReconciliationOutcome.NONE, fixedNow.minusMinutes(10));
        Fixture cancelled = createFixture(PaymentTransactionStatus.CANCELLED, ReconciliationOutcome.NONE, fixedNow.minusMinutes(10));
        Fixture reconRequired = createFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED, ReconciliationOutcome.NONE, fixedNow.minusMinutes(10));
        Fixture reconciled = createFixture(PaymentTransactionStatus.RECONCILED, ReconciliationOutcome.REFUNDED_TO_CUSTOMER, fixedNow.minusMinutes(10));

        int firstRunExpired = expirationJob.expirePendingTransactions(fixedClock);
        assertThat(firstRunExpired).isEqualTo(3);

        assertThat(transactionRepository.findById(past1.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.EXPIRED);
        assertThat(transactionRepository.findById(past2.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.EXPIRED);
        assertThat(transactionRepository.findById(boundary.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.EXPIRED);
        assertThat(transactionRepository.findById(future.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.PENDING);

        assertThat(transactionRepository.findById(succeeded.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.SUCCEEDED);
        assertThat(transactionRepository.findById(failed.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.FAILED);
        assertThat(transactionRepository.findById(cancelled.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.CANCELLED);
        assertThat(transactionRepository.findById(reconRequired.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(transactionRepository.findById(reconciled.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.RECONCILED);

        // Verify Payment, SellerOrder, Order, PaymentTransactionItem untouched
        assertThat(paymentRepository.findById(past1.payment().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(sellerOrderRepository.findById(past1.sellerOrder().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(orderRepository.findById(past1.order().getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.PENDING);
        List<PaymentTransactionItem> past1Items = transactionItemRepository.findByTransactionIdOrderByIdAsc(past1.tx().getId());
        assertThat(past1Items).hasSize(1);
        assertThat(past1Items.get(0).getAllocatedAmount()).isEqualByComparingTo("100000.00");

        // Idempotent second run -> 0 expired, no unexpected changes
        int secondRunExpired = expirationJob.expirePendingTransactions(fixedClock);
        assertThat(secondRunExpired).isZero();
        assertThat(transactionRepository.findById(future.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.PENDING);
    }

    @Test
    void shouldNotOverwriteTransactionsConfirmedByIpnOrClosedByRetry() {
        LocalDateTime now = LocalDateTime.now(VnPayService.APP_ZONE).truncatedTo(ChronoUnit.MILLIS);

        // 1. Confirmed by IPN -> SUCCEEDED; later job tick in the future must NOT overwrite to EXPIRED
        Fixture ipnFixture = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, now.plusMinutes(10));
        Map<String, String> ipnParams = new TreeMap<>();
        ipnParams.put("vnp_Amount", "10000000");
        ipnParams.put("vnp_BankCode", "NCB");
        ipnParams.put("vnp_OrderInfo", "Thanh toan don hang");
        ipnParams.put("vnp_ResponseCode", "00");
        ipnParams.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        ipnParams.put("vnp_TransactionNo", "14099901");
        ipnParams.put("vnp_TransactionStatus", "00");
        ipnParams.put("vnp_TxnRef", ipnFixture.tx().getTxnRef());
        ipnParams.put("vnp_SecureHash", vnPaySigner.sign(ipnParams, vnPayProperties.getHashSecret()));

        assertThat(vnPayService.handleIpn(ipnParams).rspCode()).isEqualTo("00");
        assertThat(transactionRepository.findById(ipnFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.SUCCEEDED);

        // 2. Closed by Retry -> old tx CANCELLED, new tx PENDING
        Fixture retryFixture = createFixture(PaymentTransactionStatus.PENDING, ReconciliationOutcome.NONE, now.plusMinutes(10));
        vnPayService.retryPayment(
            retryFixture.customer().getId(),
            new VnPayCreatePaymentRequest(retryFixture.order().getId()),
            "127.0.0.1"
        );
        assertThat(transactionRepository.findById(retryFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.CANCELLED);

        // Run expiration job 11 minutes later -> SUCCEEDED stays SUCCEEDED, CANCELLED stays CANCELLED,
        // while the retry's new PENDING (expires at +15m) stays PENDING!
        LocalDateTime later = now.plusMinutes(11);
        Clock laterClock = Clock.fixed(later.atZone(VnPayService.APP_ZONE).toInstant(), VnPayService.APP_ZONE);
        int expired = expirationJob.expirePendingTransactions(laterClock);
        assertThat(expired).isZero();

        assertThat(transactionRepository.findById(ipnFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.SUCCEEDED);
        assertThat(transactionRepository.findById(retryFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.CANCELLED);
    }

    private Fixture createFixture(
        PaymentTransactionStatus status,
        ReconciliationOutcome outcome,
        LocalDateTime expiresAt
    ) {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        Store store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Job Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("job-store-" + UUID.randomUUID().toString().substring(0, 6))
            .status(StoreStatus.ACTIVE)
            .build());

        BigDecimal amount = new BigDecimal("100000.00");
        Order order = orderRepository.saveAndFlush(Order.builder()
            .orderCode("ORD-JOB-" + UUID.randomUUID().toString().substring(0, 6))
            .user(customer)
            .recipientName("Job Buyer")
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Test St")
            .subtotal(amount)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(amount)
            .orderStatus(OrderStatus.PENDING)
            .build());

        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO-JOB-" + UUID.randomUUID().toString().substring(0, 6))
            .order(order)
            .store(store)
            .subtotal(amount)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(amount)
            .status(SellerOrderStatus.PENDING)
            .build());

        Payment payment = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(sellerOrder)
            .paymentMethod(PaymentMethod.VNPAY)
            .amount(amount)
            .paymentStatus(status == PaymentTransactionStatus.SUCCEEDED ? PaymentStatus.PAID : PaymentStatus.PENDING)
            .build());

        PaymentTransaction tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
            .order(order)
            .user(customer)
            .txnRef("VNPJOB" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase())
            .provider(PaymentProvider.VNPAY)
            .amount(amount)
            .status(status)
            .reconciliationOutcome(outcome)
            .expiresAt(expiresAt)
            .build());

        transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
            .transaction(tx)
            .sellerOrder(sellerOrder)
            .payment(payment)
            .allocatedAmount(amount)
            .build());

        return new Fixture(customer, order, sellerOrder, payment, tx);
    }

    private User createUser(String roleName) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
            .email("vnpay-job-" + roleName.toLowerCase() + "-" + suffix + "@test.com")
            .passwordHash(passwordEncoder.encode("Secret123!"))
            .fullName("Job " + roleName)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName)
            .orElseThrow(() -> new IllegalStateException("Missing role " + roleName));
        userRoleRepository.saveAndFlush(UserRole.builder()
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private record Fixture(
        User customer,
        Order order,
        SellerOrder sellerOrder,
        Payment payment,
        PaymentTransaction tx
    ) {}
}
