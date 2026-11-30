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
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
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
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class VnPayRetryIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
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
    @Autowired private JwtService jwtService;
    @Autowired private VnPayProperties vnPayProperties;
    @Autowired private VnPaySigner vnPaySigner;
    @Autowired private TransactionTemplate transactionTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @Test
    void shouldRetrySuccessfullyAfterFailedExpiredCancelledAndNonSettledReconciled() throws Exception {
        for (PaymentTransactionStatus prevStatus : List.of(
            PaymentTransactionStatus.FAILED,
            PaymentTransactionStatus.EXPIRED,
            PaymentTransactionStatus.CANCELLED
        )) {
            Fixture f = createMultiStoreFixture(
                new BigDecimal("100000.00"),
                new BigDecimal("50000.00"),
                prevStatus,
                ReconciliationOutcome.NONE,
                LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
                LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
            );
            String token = tokenFor(f.customer(), "CUSTOMER");
            String oldTxnRef = f.tx().getTxnRef();

            mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"orderId\":" + f.order().getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.amount").value(150000.00))
                .andExpect(jsonPath("$.data.txnRef").value(org.hamcrest.Matchers.not(oldTxnRef)));

            List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(f.order().getId());
            assertThat(txs).hasSize(2);
            PaymentTransaction newTx = txs.get(0);
            PaymentTransaction oldTx = txs.get(1);
            assertThat(oldTx.getStatus()).isEqualTo(prevStatus);
            assertThat(oldTx.getTxnRef()).isEqualTo(oldTxnRef);
            assertThat(newTx.getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);
            assertThat(newTx.getTxnRef()).isNotEqualTo(oldTxnRef);
            assertThat(newTx.getAmount()).isEqualByComparingTo("150000.00");
            assertThat(transactionItemRepository.findByTransactionIdOrderByIdAsc(newTx.getId())).hasSize(2);
            assertThat(paymentRepository.findById(f.p1().getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PENDING);
        }

        // Also allowed after RECONCILED with REFUNDED_TO_CUSTOMER or DUPLICATE_OR_INVALID
        for (ReconciliationOutcome outcome : List.of(
            ReconciliationOutcome.REFUNDED_TO_CUSTOMER,
            ReconciliationOutcome.DUPLICATE_OR_INVALID
        )) {
            Fixture f = createMultiStoreFixture(
                new BigDecimal("100000.00"),
                new BigDecimal("50000.00"),
                PaymentTransactionStatus.RECONCILED,
                outcome,
                LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
                LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
            );
            String token = tokenFor(f.customer(), "CUSTOMER");
            mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"orderId\":" + f.order().getId() + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.amount").value(150000.00));
        }
    }

    @Test
    void shouldClosePendingTransactionAndRejectLateSuccessIpnToReconciliation() throws Exception {
        // 1. Old PENDING not expired -> closed as CANCELLED; new PENDING created; late IPN -> RECONCILIATION_REQUIRED
        Fixture activePending = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(10),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2)
        );
        String token1 = tokenFor(activePending.customer(), "CUSTOMER");
        String oldTxnRef1 = activePending.tx().getTxnRef();

        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + activePending.order().getId() + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.txnRef").value(org.hamcrest.Matchers.not(oldTxnRef1)));

        PaymentTransaction closedOld = transactionRepository.findById(activePending.tx().getId()).orElseThrow();
        assertThat(closedOld.getStatus()).isEqualTo(PaymentTransactionStatus.CANCELLED);

        List<PaymentTransaction> txs1 = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(activePending.order().getId());
        assertThat(txs1).hasSize(2);
        assertThat(txs1.get(0).getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);

        // Late 00/00 IPN for oldTxnRef1 (which is now CANCELLED) must go to RECONCILIATION_REQUIRED and NOT mark PAID
        Map<String, String> lateIpnParams = buildSignedParams(oldTxnRef1, 15000000L, "00", "00", "14099801");
        MockHttpServletRequestBuilder lateIpnReq = get("/api/v1/payments/vnpay/ipn");
        lateIpnParams.forEach(lateIpnReq::param);
        mockMvc.perform(lateIpnReq)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        PaymentTransaction reconciledOld = transactionRepository.findById(activePending.tx().getId()).orElseThrow();
        assertThat(reconciledOld.getStatus()).isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(reconciledOld.getGatewayTransactionNo()).isEqualTo("14099801");
        assertThat(paymentRepository.findById(activePending.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(activePending.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // 2. Old PENDING already past expiresAt -> closed as EXPIRED; new PENDING created
        Fixture expiredPending = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(1),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(16)
        );
        String token2 = tokenFor(expiredPending.customer(), "CUSTOMER");

        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + token2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + expiredPending.order().getId() + "}"))
            .andExpect(status().isOk());

        assertThat(transactionRepository.findById(expiredPending.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.EXPIRED);
        List<PaymentTransaction> txs2 = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(expiredPending.order().getId());
        assertThat(txs2).hasSize(2);
        assertThat(txs2.get(0).getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);
    }

    @Test
    void shouldRecalculateAllocationsExcludingCancelledSellerOrderWithoutMutatingOldSnapshot() throws Exception {
        Fixture f = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.FAILED,
            ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );
        // Cancel seller order 1 & its payment
        f.so1().setStatus(SellerOrderStatus.CANCELLED);
        sellerOrderRepository.saveAndFlush(f.so1());
        f.p1().setPaymentStatus(PaymentStatus.CANCELLED);
        paymentRepository.saveAndFlush(f.p1());

        String token = tokenFor(f.customer(), "CUSTOMER");
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + f.order().getId() + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.amount").value(50000.00));

        // Old transaction & items remain intact (150000, 2 items)
        PaymentTransaction oldTx = transactionRepository.findById(f.tx().getId()).orElseThrow();
        assertThat(oldTx.getAmount()).isEqualByComparingTo("150000.00");
        assertThat(transactionItemRepository.findByTransactionIdOrderByIdAsc(oldTx.getId())).hasSize(2);

        // New transaction has only active SellerOrder 2 (50000, 1 item)
        List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(f.order().getId());
        assertThat(txs).hasSize(2);
        PaymentTransaction newTx = txs.get(0);
        assertThat(newTx.getAmount()).isEqualByComparingTo("50000.00");
        List<PaymentTransactionItem> newItems = transactionItemRepository.findByTransactionIdOrderByIdAsc(newTx.getId());
        assertThat(newItems).hasSize(1);
        assertThat(newItems.get(0).getSellerOrder().getId()).isEqualTo(f.so2().getId());
        assertThat(newItems.get(0).getAllocatedAmount()).isEqualByComparingTo("50000.00");
    }

    @Test
    void shouldRejectRetryForInvalidOrderOrTransactionOrPaymentState() throws Exception {
        // 1. Order CANCELLED -> 409 ORDER_CANCELLED
        Fixture cancelledOrder = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.FAILED, ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );
        cancelledOrder.order().setOrderStatus(OrderStatus.CANCELLED);
        orderRepository.saveAndFlush(cancelledOrder.order());
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(cancelledOrder.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + cancelledOrder.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ORDER_CANCELLED"));

        // 2. Order past deadline -> 409 ORDER_PAYMENT_EXPIRED
        Fixture expiredOrder = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.EXPIRED, ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(20),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(35)
        );
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(expiredOrder.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + expiredOrder.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ORDER_PAYMENT_EXPIRED"));

        // 3. Existing SUCCEEDED -> 409 PAYMENT_ALREADY_CONFIRMED
        Fixture succeeded = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.SUCCEEDED, ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(10),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2)
        );
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(succeeded.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + succeeded.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_ALREADY_CONFIRMED"));

        // 4. Existing RECONCILIATION_REQUIRED -> 409 PAYMENT_ALREADY_CONFIRMED
        Fixture recRequired = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.RECONCILIATION_REQUIRED, ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(recRequired.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + recRequired.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_ALREADY_CONFIRMED"));

        // 5. Existing RECONCILED + SETTLED_MANUALLY -> 409 PAYMENT_ALREADY_CONFIRMED
        Fixture settledManually = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.RECONCILED, ReconciliationOutcome.SETTLED_MANUALLY,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(settledManually.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + settledManually.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_ALREADY_CONFIRMED"));

        // 6. Payment not PENDING (e.g. PAID) -> 409 INVALID_PAYMENT_STATE
        Fixture invalidPayment = createMultiStoreFixture(
            new BigDecimal("100000.00"), new BigDecimal("50000.00"),
            PaymentTransactionStatus.FAILED, ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );
        invalidPayment.p1().setPaymentStatus(PaymentStatus.PAID);
        paymentRepository.saveAndFlush(invalidPayment.p1());
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(invalidPayment.customer(), "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + invalidPayment.order().getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAYMENT_STATE"));

        // 7. Other customer -> 403 ACCESS_DENIED
        User otherUser = createUser("CUSTOMER");
        mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                .header("Authorization", "Bearer " + tokenFor(otherUser, "CUSTOMER"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + invalidPayment.order().getId() + "}"))
            .andExpect(status().isForbidden());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldAllowOnlyOnePendingTransactionUnderConcurrentRetryRequests() throws Exception {
        Fixture f = transactionTemplate.execute(status -> createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.FAILED,
            ReconciliationOutcome.NONE,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(2),
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        ));
        String token = tokenFor(f.customer(), "CUSTOMER");

        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);

            Callable<Integer> call = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/v1/payments/vnpay/retry")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + f.order().getId() + "}"))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> f1 = pool.submit(call);
            Future<Integer> f2 = pool.submit(call);
            ready.await();
            start.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            pool.shutdown();
            assertThat(statuses).containsOnly(200);

            List<PaymentTransaction> allTxs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(f.order().getId());
            assertThat(allTxs).hasSize(3); // 1 FAILED + 1 CANCELLED + 1 PENDING
            long pendingCount = allTxs.stream().filter(t -> t.getStatus() == PaymentTransactionStatus.PENDING).count();
            long cancelledCount = allTxs.stream().filter(t -> t.getStatus() == PaymentTransactionStatus.CANCELLED).count();
            assertThat(pendingCount).isEqualTo(1);
            assertThat(cancelledCount).isEqualTo(1);
            assertThat(allTxs.stream().map(PaymentTransaction::getTxnRef).distinct().count()).isEqualTo(3);
        } finally {
            transactionTemplate.executeWithoutResult(status -> {
                List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(f.order().getId());
                for (PaymentTransaction tx : txs) {
                    transactionItemRepository.deleteAll(transactionItemRepository.findByTransactionIdOrderByIdAsc(tx.getId()));
                    transactionRepository.deleteById(tx.getId());
                }
                paymentRepository.deleteById(f.p1().getId());
                paymentRepository.deleteById(f.p2().getId());
                sellerOrderRepository.deleteById(f.so1().getId());
                sellerOrderRepository.deleteById(f.so2().getId());
                orderRepository.deleteById(f.order().getId());
                storeRepository.deleteById(f.store1().getId());
                storeRepository.deleteById(f.store2().getId());
            });
        }
    }

    private Map<String, String> buildSignedParams(
        String txnRef,
        long vnpAmount,
        String responseCode,
        String transactionStatus,
        String transactionNo
    ) {
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Amount", String.valueOf(vnpAmount));
        params.put("vnp_BankCode", "NCB");
        params.put("vnp_CurrCode", vnPayProperties.getCurrCode());
        params.put("vnp_OrderInfo", "Thanh toan don hang");
        params.put("vnp_PayDate", "20261201030000");
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        params.put("vnp_TransactionNo", transactionNo);
        params.put("vnp_TransactionStatus", transactionStatus);
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_SecureHash", vnPaySigner.sign(params, vnPayProperties.getHashSecret()));
        return params;
    }

    private Fixture createMultiStoreFixture(
        BigDecimal amount1,
        BigDecimal amount2,
        PaymentTransactionStatus txStatus,
        ReconciliationOutcome outcome,
        LocalDateTime expiresAt,
        LocalDateTime orderCreatedAt
    ) {
        User customer = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");

        Store store1 = createStore(seller1);
        Store store2 = createStore(seller2);

        BigDecimal total = amount1.add(amount2);
        Order order = orderRepository.saveAndFlush(Order.builder()
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 8))
            .user(customer)
            .recipientName("Test Buyer")
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Test St")
            .subtotal(total)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(total)
            .orderStatus(OrderStatus.PENDING)
            .createdAt(orderCreatedAt)
            .build());

        SellerOrder so1 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO1-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order)
            .store(store1)
            .subtotal(amount1)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(amount1)
            .status(SellerOrderStatus.PENDING)
            .build());

        SellerOrder so2 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO2-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order)
            .store(store2)
            .subtotal(amount2)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(amount2)
            .status(SellerOrderStatus.PENDING)
            .build());

        Payment p1 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so1)
            .paymentMethod(PaymentMethod.VNPAY)
            .amount(amount1)
            .paymentStatus(PaymentStatus.PENDING)
            .build());

        Payment p2 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so2)
            .paymentMethod(PaymentMethod.VNPAY)
            .amount(amount2)
            .paymentStatus(PaymentStatus.PENDING)
            .build());

        PaymentTransaction tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
            .order(order)
            .user(customer)
            .txnRef("VNP" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase())
            .provider(PaymentProvider.VNPAY)
            .amount(total)
            .status(txStatus)
            .reconciliationOutcome(outcome)
            .expiresAt(expiresAt)
            .build());

        transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
            .transaction(tx)
            .sellerOrder(so1)
            .payment(p1)
            .allocatedAmount(amount1)
            .build());

        transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
            .transaction(tx)
            .sellerOrder(so2)
            .payment(p2)
            .allocatedAmount(amount2)
            .build());

        return new Fixture(customer, seller1, seller2, store1, store2, order, so1, so2, p1, p2, tx);
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private User createUser(String roleName) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
            .email("vnpay-retry-" + roleName.toLowerCase() + "-" + suffix + "@test.com")
            .passwordHash(passwordEncoder.encode("Secret123!"))
            .fullName("Test " + roleName)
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

    private Store createStore(User seller) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Retry Store " + suffix)
            .slug("retry-store-" + suffix)
            .status(StoreStatus.ACTIVE)
            .build());
    }

    private record Fixture(
        User customer,
        User seller1,
        User seller2,
        Store store1,
        Store store2,
        Order order,
        SellerOrder so1,
        SellerOrder so2,
        Payment p1,
        Payment p2,
        PaymentTransaction tx
    ) {}
}
