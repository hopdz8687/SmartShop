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
import com.smartshop.modules.payment.entity.PaymentProvider;
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.entity.ReconciliationOutcome;
import com.smartshop.modules.payment.repository.PaymentTransactionItemRepository;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
import com.smartshop.modules.payment.service.VnPayService;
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
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class AdminPaymentReconciliationIntegrationTest {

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
    @Autowired private TransactionTemplate transactionTemplate;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    @Test
    void shouldEnforceAdminOnlyAuthorizationAcrossAllReconciliationEndpoints() throws Exception {
        Fixture f = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        User customer = f.customer();
        User seller = f.seller1();
        String customerToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        String body = """
            {
              "outcome": "DUPLICATE_OR_INVALID",
              "reconciliationNote": "Unauthorized test"
            }
            """;

        // Anonymous -> 401
        mockMvc.perform(get("/api/v1/admin/payments/reconciliation")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/admin/payments/transactions/" + f.tx().getId())).andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isUnauthorized());

        // CUSTOMER & SELLER -> 403
        for (String token : List.of(customerToken, sellerToken)) {
            mockMvc.perform(get("/api/v1/admin/payments/reconciliation")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/v1/admin/payments/transactions/" + f.tx().getId())
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
            mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        }
    }

    @Test
    void shouldListPaginateFilterAndReturnDetailWithAllocationsForAdmin() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        Fixture rec1 = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        Fixture rec2 = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        Fixture succeeded = createMultiStoreFixture(PaymentTransactionStatus.SUCCEEDED);

        // Default list -> RECONCILIATION_REQUIRED only
        mockMvc.perform(get("/api/v1/admin/payments/reconciliation")
                .header("Authorization", "Bearer " + adminToken)
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.content[*].txnRef").value(org.hamcrest.Matchers.hasItems(
                rec1.tx().getTxnRef(), rec2.tx().getTxnRef()
            )))
            .andExpect(jsonPath("$.data.content[*].txnRef").value(org.hamcrest.Matchers.not(
                org.hamcrest.Matchers.hasItem(succeeded.tx().getTxnRef())
            )));

        // Filter by keyword (txnRef) + orderId
        mockMvc.perform(get("/api/v1/admin/payments/reconciliation")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "RECONCILIATION_REQUIRED")
                .param("orderId", rec1.order().getId().toString())
                .param("keyword", rec1.tx().getTxnRef()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].txnRef").value(rec1.tx().getTxnRef()));

        // Filter by SUCCEEDED
        mockMvc.perform(get("/api/v1/admin/payments/reconciliation")
                .header("Authorization", "Bearer " + adminToken)
                .param("status", "SUCCEEDED")
                .param("keyword", succeeded.tx().getTxnRef()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(1))
            .andExpect(jsonPath("$.data.content[0].status").value("SUCCEEDED"));

        // Detail endpoint -> includes VNPay evidence + 2 allocations
        mockMvc.perform(get("/api/v1/admin/payments/transactions/" + rec1.tx().getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.txnRef").value(rec1.tx().getTxnRef()))
            .andExpect(jsonPath("$.data.orderId").value(rec1.order().getId()))
            .andExpect(jsonPath("$.data.gatewayTransactionNo").value("14099111"))
            .andExpect(jsonPath("$.data.allocations.length()").value(2))
            .andExpect(jsonPath("$.data.allocations[0].paymentMethod").value("VNPAY"))
            .andExpect(jsonPath("$.data.allocations[0].paymentStatus").value("PENDING"));
    }

    @Test
    void shouldSettleManuallyAndMarkAllPaymentsPaidWhileKeepingSellerOrdersPending() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");
        Fixture f = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);

        String req = """
            {
              "outcome": "SETTLED_MANUALLY",
              "reconciliationReference": "VNP-PORTAL-20261201-01",
              "reconciliationNote": "Verified settled on VNPay Merchant Portal"
            }
            """;

        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(req))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RECONCILED"))
            .andExpect(jsonPath("$.data.reconciliationOutcome").value("SETTLED_MANUALLY"))
            .andExpect(jsonPath("$.data.reconciledByUserId").value(admin.getId()))
            .andExpect(jsonPath("$.data.reconciliationReference").value("VNP-PORTAL-20261201-01"))
            .andExpect(jsonPath("$.data.gatewayTransactionNo").value("14099111"));

        PaymentTransaction updatedTx = transactionRepository.findById(f.tx().getId()).orElseThrow();
        assertThat(updatedTx.getStatus()).isEqualTo(PaymentTransactionStatus.RECONCILED);
        assertThat(updatedTx.getReconciliationOutcome()).isEqualTo(ReconciliationOutcome.SETTLED_MANUALLY);
        assertThat(updatedTx.getReconciledAt()).isNotNull();
        assertThat(updatedTx.getReconciledByUser().getId()).isEqualTo(admin.getId());
        assertThat(updatedTx.getGatewayTransactionNo()).isEqualTo("14099111"); // preserved

        Payment p1 = paymentRepository.findById(f.p1().getId()).orElseThrow();
        Payment p2 = paymentRepository.findById(f.p2().getId()).orElseThrow();
        assertThat(p1.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p1.getCollectedBy()).isEqualTo("VNPAY");
        assertThat(p1.getPaidAt()).isNotNull();
        assertThat(p2.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(p2.getCollectedBy()).isEqualTo("VNPAY");

        // SellerOrders must remain PENDING
        assertThat(sellerOrderRepository.findById(f.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(f.so2().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);

        // Re-reconciling RECONCILED transaction -> 409 INVALID_TRANSACTION_STATE
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(req))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_TRANSACTION_STATE"));
    }

    @Test
    void shouldRejectSettledManuallyAndRollbackWhenSellerOrderCancelledPaymentInvalidOrAllocationMismatch() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        String settleBody = """
            {
              "outcome": "SETTLED_MANUALLY",
              "reconciliationReference": "VNP-REF-FAIL",
              "reconciliationNote": "Attempt manual settle"
            }
            """;

        // 1. SellerOrder CANCELLED -> 409, p1 NOT PAID, tx stays RECONCILIATION_REQUIRED
        Fixture cancelledSo = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        cancelledSo.so2().setStatus(SellerOrderStatus.CANCELLED);
        sellerOrderRepository.saveAndFlush(cancelledSo.so2());
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + cancelledSo.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(settleBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("RECONCILIATION_SETTLEMENT_INELIGIBLE"));
        assertThat(paymentRepository.findById(cancelledSo.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(transactionRepository.findById(cancelledSo.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);

        // 2. Payment CANCELLED -> 409, p1 NOT PAID
        Fixture invalidPay = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        invalidPay.p2().setPaymentStatus(PaymentStatus.CANCELLED);
        paymentRepository.saveAndFlush(invalidPay.p2());
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + invalidPay.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(settleBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("RECONCILIATION_SETTLEMENT_INELIGIBLE"));
        assertThat(paymentRepository.findById(invalidPay.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // 3. Allocation amount mismatch -> 409, p1 & p2 NOT PAID
        Fixture badAlloc = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        List<PaymentTransactionItem> items = transactionItemRepository.findByTransactionIdOrderByIdAsc(badAlloc.tx().getId());
        items.get(1).setAllocatedAmount(new BigDecimal("10000.00"));
        transactionItemRepository.saveAndFlush(items.get(1));
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + badAlloc.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON).content(settleBody))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("RECONCILIATION_SETTLEMENT_INELIGIBLE"));
        assertThat(paymentRepository.findById(badAlloc.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(badAlloc.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void shouldReconcileRefundedToCustomerAndDuplicateOrInvalidWithoutMarkingPaymentsPaid() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        // Validation error: REFUNDED_TO_CUSTOMER without refundAmount -> 400
        Fixture fRefund = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + fRefund.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "outcome": "REFUNDED_TO_CUSTOMER",
                      "reconciliationReference": "REF-001",
                      "reconciliationNote": "Missing refund amount"
                    }
                    """))
            .andExpect(status().isBadRequest());

        // Valid REFUNDED_TO_CUSTOMER -> RECONCILED, Payments remain PENDING
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + fRefund.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "outcome": "REFUNDED_TO_CUSTOMER",
                      "refundAmount": 150000.00,
                      "reconciliationReference": "VNP-REFUND-8899",
                      "reconciliationNote": "Refunded manually via VNPay Merchant Portal"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RECONCILED"))
            .andExpect(jsonPath("$.data.reconciliationOutcome").value("REFUNDED_TO_CUSTOMER"))
            .andExpect(jsonPath("$.data.reconciledRefundAmount").value(150000.00))
            .andExpect(jsonPath("$.data.reconciliationReference").value("VNP-REFUND-8899"));

        assertThat(paymentRepository.findById(fRefund.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(fRefund.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // Valid DUPLICATE_OR_INVALID -> RECONCILED, Payments remain PENDING
        Fixture fDup = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        mockMvc.perform(put("/api/v1/admin/payments/transactions/" + fDup.tx().getId() + "/reconcile")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "outcome": "DUPLICATE_OR_INVALID",
                      "reconciliationReference": "DUP-01",
                      "reconciliationNote": "Duplicate notification; no funds captured"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RECONCILED"))
            .andExpect(jsonPath("$.data.reconciliationOutcome").value("DUPLICATE_OR_INVALID"));

        assertThat(paymentRepository.findById(fDup.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldAllowOnlyOneAdminReconciliationUnderConcurrentRequests() throws Exception {
        final Fixture[] holder = new Fixture[1];
        final String[] tokens = new String[2];
        transactionTemplate.executeWithoutResult(status -> {
            holder[0] = createMultiStoreFixture(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
            tokens[0] = tokenFor(createUser("ADMIN"), "ADMIN");
            tokens[1] = tokenFor(createUser("ADMIN"), "ADMIN");
        });
        Fixture f = holder[0];

        try {
            String req = """
                {
                  "outcome": "SETTLED_MANUALLY",
                  "reconciliationReference": "VNP-CONC-01",
                  "reconciliationNote": "Concurrent settle test"
                }
                """;

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);

            Callable<Integer> c1 = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                        .header("Authorization", "Bearer " + tokens[0])
                        .contentType(MediaType.APPLICATION_JSON).content(req))
                    .andReturn().getResponse().getStatus();
            };
            Callable<Integer> c2 = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(put("/api/v1/admin/payments/transactions/" + f.tx().getId() + "/reconcile")
                        .header("Authorization", "Bearer " + tokens[1])
                        .contentType(MediaType.APPLICATION_JSON).content(req))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> f1 = pool.submit(c1);
            Future<Integer> f2 = pool.submit(c2);
            ready.await();
            start.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            pool.shutdown();

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            assertThat(transactionRepository.findById(f.tx().getId()).orElseThrow().getStatus())
                .isEqualTo(PaymentTransactionStatus.RECONCILED);
            assertThat(paymentRepository.findById(f.p1().getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
            assertThat(paymentRepository.findById(f.p2().getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
        } finally {
            transactionTemplate.executeWithoutResult(status -> {
                transactionItemRepository.deleteAll(transactionItemRepository.findByTransactionIdOrderByIdAsc(f.tx().getId()));
                transactionRepository.deleteById(f.tx().getId());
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

    private Fixture createMultiStoreFixture(PaymentTransactionStatus txStatus) {
        User customer = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");
        Store store1 = createStore(seller1);
        Store store2 = createStore(seller2);

        BigDecimal a1 = new BigDecimal("100000.00");
        BigDecimal a2 = new BigDecimal("50000.00");
        BigDecimal total = a1.add(a2);

        Order order = orderRepository.saveAndFlush(Order.builder()
            .orderCode("ORD-REC-" + UUID.randomUUID().toString().substring(0, 8))
            .user(customer)
            .recipientName("Rec Buyer")
            .recipientPhone("0900000000")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Test St")
            .subtotal(total)
            .shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2))
            .totalAmount(total)
            .orderStatus(OrderStatus.PENDING)
            .build());

        SellerOrder so1 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO1-REC-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order).store(store1).subtotal(a1).shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2)).totalAmount(a1).status(SellerOrderStatus.PENDING).build());
        SellerOrder so2 = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .sellerOrderCode("SO2-REC-" + UUID.randomUUID().toString().substring(0, 8))
            .order(order).store(store2).subtotal(a2).shippingFee(BigDecimal.ZERO.setScale(2))
            .discountAmount(BigDecimal.ZERO.setScale(2)).totalAmount(a2).status(SellerOrderStatus.PENDING).build());

        Payment p1 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so1).paymentMethod(PaymentMethod.VNPAY).amount(a1).paymentStatus(PaymentStatus.PENDING).build());
        Payment p2 = paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so2).paymentMethod(PaymentMethod.VNPAY).amount(a2).paymentStatus(PaymentStatus.PENDING).build());

        PaymentTransaction tx = transactionRepository.saveAndFlush(PaymentTransaction.builder()
            .order(order)
            .user(customer)
            .txnRef("VNPREC" + UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase())
            .provider(PaymentProvider.VNPAY)
            .amount(total)
            .status(txStatus)
            .gatewayTransactionNo("14099111")
            .gatewayResponseCode("00")
            .bankCode("NCB")
            .payDate("20261201033000")
            .reconciliationOutcome(ReconciliationOutcome.NONE)
            .expiresAt(LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5))
            .build());

        transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
            .transaction(tx).sellerOrder(so1).payment(p1).allocatedAmount(a1).build());
        transactionItemRepository.saveAndFlush(PaymentTransactionItem.builder()
            .transaction(tx).sellerOrder(so2).payment(p2).allocatedAmount(a2).build());

        return new Fixture(customer, seller1, seller2, store1, store2, order, so1, so2, p1, p2, tx);
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private User createUser(String roleName) {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User user = userRepository.saveAndFlush(User.builder()
            .email("vnpay-rec-" + roleName.toLowerCase() + "-" + suffix + "@test.com")
            .passwordHash(passwordEncoder.encode("Secret123!"))
            .fullName("Rec " + roleName)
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
            .user(seller).storeName("Rec Store " + suffix).slug("rec-store-" + suffix).status(StoreStatus.ACTIVE).build());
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
