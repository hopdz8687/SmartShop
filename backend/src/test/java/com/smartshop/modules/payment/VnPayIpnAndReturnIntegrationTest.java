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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class VnPayIpnAndReturnIntegrationTest {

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
    void shouldRejectInvalidIpnSignatureMerchantAmountCurrencyMissingParamsAndUnknownTxnRef() throws Exception {
        Fixture fixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );

        // 1. Invalid signature -> 97
        Map<String, String> badSigParams = buildSignedParams(
            fixture.tx().getTxnRef(),
            15000000L,
            "00",
            "00",
            "14099001"
        );
        badSigParams.put("vnp_SecureHash", "0000deadbeef");
        performSignedGet("/api/v1/payments/vnpay/ipn", badSigParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("97"));

        // 2. Wrong merchant code (valid signature) -> 99
        Map<String, String> wrongMerchant = baseParams(
            fixture.tx().getTxnRef(), 15000000L, "00", "00", "14099001"
        );
        wrongMerchant.put("vnp_TmnCode", "OTHER_TMN");
        signParams(wrongMerchant);
        performSignedGet("/api/v1/payments/vnpay/ipn", wrongMerchant)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 3. Wrong currency (valid signature) -> 99
        Map<String, String> wrongCurrency = baseParams(
            fixture.tx().getTxnRef(), 15000000L, "00", "00", "14099001"
        );
        wrongCurrency.put("vnp_CurrCode", "USD");
        signParams(wrongCurrency);
        performSignedGet("/api/v1/payments/vnpay/ipn", wrongCurrency)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 4. Missing required parameter (valid signature) -> 99
        Map<String, String> missingParam = baseParams(
            fixture.tx().getTxnRef(), 15000000L, "00", "00", "14099001"
        );
        missingParam.remove("vnp_TransactionStatus");
        signParams(missingParam);
        performSignedGet("/api/v1/payments/vnpay/ipn", missingParam)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 5. Unknown txnRef (valid signature) -> 01
        Map<String, String> unknownTxn = buildSignedParams(
            "VNP_UNKNOWN_" + UUID.randomUUID().toString().substring(0, 8),
            15000000L,
            "00",
            "00",
            "14099001"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", unknownTxn)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("01"));

        // 6. Wrong amount (valid signature) -> 04
        Map<String, String> wrongAmount = buildSignedParams(
            fixture.tx().getTxnRef(),
            14900000L,
            "00",
            "00",
            "14099001"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", wrongAmount)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("04"));

        PaymentTransaction unchangedTx = transactionRepository.findById(fixture.tx().getId()).orElseThrow();
        assertThat(unchangedTx.getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void shouldRejectIpnWhenRequiredPayApiParamsMissingOrInvalidFormatWithoutMutatingState() throws Exception {
        Fixture fixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );
        String txnRef = fixture.tx().getTxnRef();

        // 1. Missing vnp_BankCode (and whitespace-only)
        Map<String, String> missingBankCode = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        missingBankCode.remove("vnp_BankCode");
        signParams(missingBankCode);
        performSignedGet("/api/v1/payments/vnpay/ipn", missingBankCode)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        Map<String, String> blankBankCode = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        blankBankCode.put("vnp_BankCode", "   ");
        signParams(blankBankCode);
        performSignedGet("/api/v1/payments/vnpay/ipn", blankBankCode)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 2. Missing vnp_TransactionNo
        Map<String, String> missingTxNo = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        missingTxNo.remove("vnp_TransactionNo");
        signParams(missingTxNo);
        performSignedGet("/api/v1/payments/vnpay/ipn", missingTxNo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 3. Missing vnp_OrderInfo (and whitespace-only)
        Map<String, String> missingOrderInfo = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        missingOrderInfo.remove("vnp_OrderInfo");
        signParams(missingOrderInfo);
        performSignedGet("/api/v1/payments/vnpay/ipn", missingOrderInfo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        Map<String, String> blankOrderInfo = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        blankOrderInfo.put("vnp_OrderInfo", "   ");
        signParams(blankOrderInfo);
        performSignedGet("/api/v1/payments/vnpay/ipn", blankOrderInfo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 4. vnp_TransactionNo non-numeric
        Map<String, String> nonNumericTxNo = baseParams(txnRef, 15000000L, "00", "00", "14099ABC");
        signParams(nonNumericTxNo);
        performSignedGet("/api/v1/payments/vnpay/ipn", nonNumericTxNo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 5. vnp_TransactionNo > 15 digits
        Map<String, String> tooLongTxNo = baseParams(txnRef, 15000000L, "00", "00", "1234567890123456");
        signParams(tooLongTxNo);
        performSignedGet("/api/v1/payments/vnpay/ipn", tooLongTxNo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // 6. vnp_BankCode invalid format (too short, special char, too long)
        for (String badBank : List.of("NC", "NCB_1", "ABCDEFGHIJKLMNOPQRSTU")) {
            Map<String, String> badBankParams = baseParams(txnRef, 15000000L, "00", "00", "14099010");
            badBankParams.put("vnp_BankCode", badBank);
            signParams(badBankParams);
            performSignedGet("/api/v1/payments/vnpay/ipn", badBankParams)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("99"));
        }

        // 7. vnp_OrderInfo > 255 characters
        Map<String, String> longOrderInfo = baseParams(txnRef, 15000000L, "00", "00", "14099010");
        longOrderInfo.put("vnp_OrderInfo", "A".repeat(256));
        signParams(longOrderInfo);
        performSignedGet("/api/v1/payments/vnpay/ipn", longOrderInfo)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("99"));

        // Verify no DB state changed
        assertThat(transactionRepository.findById(fixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(sellerOrderRepository.findById(fixture.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(fixture.so2().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);

        // 8. Optional vnp_CurrCode & vnp_PayDate omitted on valid IPN -> still succeeds
        Map<String, String> withoutOptionalParams = baseParams(txnRef, 15000000L, "00", "00", "14099011");
        withoutOptionalParams.remove("vnp_CurrCode");
        withoutOptionalParams.remove("vnp_PayDate");
        signParams(withoutOptionalParams);
        performSignedGet("/api/v1/payments/vnpay/ipn", withoutOptionalParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(transactionRepository.findById(fixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.SUCCEEDED);
    }

    @Test
    void shouldConfirmMultiStorePaymentsOnValidSuccessIpnAndKeepSellerOrdersPending() throws Exception {
        Fixture fixture = createMultiStoreFixture(
            new BigDecimal("120000.00"),
            new BigDecimal("80000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );

        Map<String, String> ipnParams = buildSignedParams(
            fixture.tx().getTxnRef(),
            20000000L,
            "00",
            "00",
            "14099881"
        );

        performSignedGet("/api/v1/payments/vnpay/ipn", ipnParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"))
            .andExpect(jsonPath("$.Message").value("Confirm Success"));

        PaymentTransaction updatedTx = transactionRepository.findById(fixture.tx().getId()).orElseThrow();
        assertThat(updatedTx.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCEEDED);
        assertThat(updatedTx.getGatewayTransactionNo()).isEqualTo("14099881");
        assertThat(updatedTx.getGatewayResponseCode()).isEqualTo("00");
        assertThat(updatedTx.getBankCode()).isEqualTo("NCB");
        assertThat(updatedTx.getPayDate()).isEqualTo("20261201023000");
        assertThat(updatedTx.getPaidAt()).isNotNull();

        Payment updatedP1 = paymentRepository.findById(fixture.p1().getId()).orElseThrow();
        Payment updatedP2 = paymentRepository.findById(fixture.p2().getId()).orElseThrow();
        assertThat(updatedP1.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(updatedP1.getCollectedBy()).isEqualTo("VNPAY");
        assertThat(updatedP1.getPaidAt()).isNotNull();
        assertThat(updatedP2.getPaymentStatus()).isEqualTo(PaymentStatus.PAID);
        assertThat(updatedP2.getCollectedBy()).isEqualTo("VNPAY");
        assertThat(updatedP2.getPaidAt()).isNotNull();

        // SellerOrders must stay PENDING (no auto-confirm)
        assertThat(sellerOrderRepository.findById(fixture.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(sellerOrderRepository.findById(fixture.so2().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
    }

    @Test
    void shouldMarkTransactionFailedOnFailedIpnWithoutMarkingPaymentsPaid() throws Exception {
        Fixture fixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );

        Map<String, String> failedParams = buildSignedParams(
            fixture.tx().getTxnRef(),
            15000000L,
            "24",
            "02",
            "14099882"
        );

        performSignedGet("/api/v1/payments/vnpay/ipn", failedParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        PaymentTransaction updatedTx = transactionRepository.findById(fixture.tx().getId()).orElseThrow();
        assertThat(updatedTx.getStatus()).isEqualTo(PaymentTransactionStatus.FAILED);
        assertThat(updatedTx.getGatewayResponseCode()).isEqualTo("24");
        assertThat(updatedTx.getPaidAt()).isNull();

        assertThat(paymentRepository.findById(fixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(sellerOrderRepository.findById(fixture.so1().getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
    }

    @Test
    void shouldMoveToReconciliationWithoutPartialPaidWhenSellerOrderCancelledOrPaymentInvalidOrExpired() throws Exception {
        // Case A: One SellerOrder CANCELLED -> no Payment marked PAID, tx -> RECONCILIATION_REQUIRED
        Fixture cancelledFixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );
        cancelledFixture.so2().setStatus(SellerOrderStatus.CANCELLED);
        sellerOrderRepository.saveAndFlush(cancelledFixture.so2());

        performSignedGet(
            "/api/v1/payments/vnpay/ipn",
            buildSignedParams(cancelledFixture.tx().getTxnRef(), 15000000L, "00", "00", "14099002")
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        PaymentTransaction txA = transactionRepository.findById(cancelledFixture.tx().getId()).orElseThrow();
        assertThat(txA.getStatus()).isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(txA.getGatewayTransactionNo()).isEqualTo("14099002");
        assertThat(paymentRepository.findById(cancelledFixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(cancelledFixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // Case B: One Payment already PAID -> remaining Payment NOT marked PAID, tx -> RECONCILIATION_REQUIRED
        Fixture invalidPaymentFixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );
        invalidPaymentFixture.p2().setPaymentStatus(PaymentStatus.CANCELLED);
        paymentRepository.saveAndFlush(invalidPaymentFixture.p2());

        performSignedGet(
            "/api/v1/payments/vnpay/ipn",
            buildSignedParams(invalidPaymentFixture.tx().getTxnRef(), 15000000L, "00", "00", "14099003")
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        PaymentTransaction txB = transactionRepository.findById(invalidPaymentFixture.tx().getId()).orElseThrow();
        assertThat(txB.getStatus()).isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(paymentRepository.findById(invalidPaymentFixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(invalidPaymentFixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.CANCELLED);

        // Case C: Transaction EXPIRED receives late 00/00 IPN -> RECONCILIATION_REQUIRED, Payments stay PENDING
        Fixture expiredFixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.EXPIRED,
            LocalDateTime.now(VnPayService.APP_ZONE).minusMinutes(5)
        );

        performSignedGet(
            "/api/v1/payments/vnpay/ipn",
            buildSignedParams(expiredFixture.tx().getTxnRef(), 15000000L, "00", "00", "14099004")
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        PaymentTransaction txC = transactionRepository.findById(expiredFixture.tx().getId()).orElseThrow();
        assertThat(txC.getStatus()).isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(txC.getGatewayTransactionNo()).isEqualTo("14099004");
        assertThat(paymentRepository.findById(expiredFixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
        assertThat(paymentRepository.findById(expiredFixture.p2().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void shouldHandleIdempotentAndConflictingIpnsSafely() throws Exception {
        // 1. Duplicate success IPN + conflicting failed IPN after SUCCEEDED
        Fixture successFixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );

        Map<String, String> okParams = buildSignedParams(
            successFixture.tx().getTxnRef(), 15000000L, "00", "00", "14099005"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", okParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        LocalDateTime firstPaidAt = transactionRepository.findById(successFixture.tx().getId()).orElseThrow().getPaidAt();
        assertThat(firstPaidAt).isNotNull();

        // Duplicate success IPN -> 02, paidAt unchanged
        performSignedGet("/api/v1/payments/vnpay/ipn", okParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("02"));
        assertThat(transactionRepository.findById(successFixture.tx().getId()).orElseThrow().getPaidAt())
            .isEqualTo(firstPaidAt);

        // Conflicting failed IPN after SUCCEEDED -> 02, remains SUCCEEDED & PAID
        Map<String, String> conflictingFail = buildSignedParams(
            successFixture.tx().getTxnRef(), 15000000L, "24", "02", "14099006"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", conflictingFail)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("02"));
        assertThat(transactionRepository.findById(successFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.SUCCEEDED);
        assertThat(paymentRepository.findById(successFixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PAID);

        // 2. Duplicate failed IPN + conflicting success IPN after FAILED
        Fixture failFixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );
        Map<String, String> failParams = buildSignedParams(
            failFixture.tx().getTxnRef(), 15000000L, "24", "02", "14099007"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", failParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));
        performSignedGet("/api/v1/payments/vnpay/ipn", failParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("02"));

        // Conflicting success IPN after FAILED -> RECONCILIATION_REQUIRED, Payment stays PENDING
        Map<String, String> conflictingSuccess = buildSignedParams(
            failFixture.tx().getTxnRef(), 15000000L, "00", "00", "14099008"
        );
        performSignedGet("/api/v1/payments/vnpay/ipn", conflictingSuccess)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));
        assertThat(transactionRepository.findById(failFixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.RECONCILIATION_REQUIRED);
        assertThat(paymentRepository.findById(failFixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldHandleConcurrentSuccessIpnsWithSingleConfirmation() throws Exception {
        Fixture fixture = transactionTemplate.execute(status -> createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        ));

        try {
            Map<String, String> ipnParams = buildSignedParams(
                fixture.tx().getTxnRef(), 15000000L, "00", "00", "14099009"
            );

            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);
            ExecutorService pool = Executors.newFixedThreadPool(2);

            Callable<String> task = () -> {
                ready.countDown();
                start.await();
                MvcResult res = performSignedGet("/api/v1/payments/vnpay/ipn", ipnParams)
                    .andExpect(status().isOk())
                    .andReturn();
                return res.getResponse().getContentAsString();
            };

            Future<String> f1 = pool.submit(task);
            Future<String> f2 = pool.submit(task);
            ready.await();
            start.countDown();

            String r1 = f1.get();
            String r2 = f2.get();
            pool.shutdown();

            List<String> responses = List.of(r1, r2);
            assertThat(responses.stream().filter(s -> s.contains("\"RspCode\":\"00\"")).count()).isEqualTo(1);
            assertThat(responses.stream().filter(s -> s.contains("\"RspCode\":\"02\"")).count()).isEqualTo(1);

            PaymentTransaction updatedTx = transactionRepository.findById(fixture.tx().getId()).orElseThrow();
            assertThat(updatedTx.getStatus()).isEqualTo(PaymentTransactionStatus.SUCCEEDED);
            assertThat(paymentRepository.findById(fixture.p1().getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
            assertThat(paymentRepository.findById(fixture.p2().getId()).orElseThrow().getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
        } finally {
            transactionTemplate.executeWithoutResult(status -> {
                transactionItemRepository.deleteAllById(
                    transactionItemRepository.findByTransactionIdOrderByIdAsc(fixture.tx().getId())
                        .stream().map(PaymentTransactionItem::getId).toList()
                );
                transactionRepository.deleteById(fixture.tx().getId());
                paymentRepository.deleteById(fixture.p1().getId());
                paymentRepository.deleteById(fixture.p2().getId());
                sellerOrderRepository.deleteById(fixture.so1().getId());
                sellerOrderRepository.deleteById(fixture.so2().getId());
                orderRepository.deleteById(fixture.order().getId());
                storeRepository.deleteById(fixture.store1().getId());
                storeRepository.deleteById(fixture.store2().getId());
            });
        }
    }

    @Test
    void shouldVerifyReturnUrlReadOnlyAndEnforceSignatureOwnershipAndNotMarkPaid() throws Exception {
        Fixture fixture = createMultiStoreFixture(
            new BigDecimal("100000.00"),
            new BigDecimal("50000.00"),
            PaymentTransactionStatus.PENDING,
            LocalDateTime.now(VnPayService.APP_ZONE).plusMinutes(15)
        );
        User otherCustomer = createUser("CUSTOMER");
        String customerToken = tokenFor(fixture.customer(), "CUSTOMER");
        String otherToken = tokenFor(otherCustomer, "CUSTOMER");

        // Signed return params claiming vnp_ResponseCode=00 while DB is still PENDING (no IPN yet)
        Map<String, String> returnParams = buildSignedParams(
            fixture.tx().getTxnRef(), 15000000L, "00", "00", "14099012"
        );

        // 1. Unauthenticated -> 401
        performSignedGet("/api/v1/payments/vnpay/return-verify", returnParams)
            .andExpect(status().isUnauthorized());

        // 2. Other customer -> 403
        MockHttpServletRequestBuilder otherReq = get("/api/v1/payments/vnpay/return-verify")
            .header("Authorization", "Bearer " + otherToken);
        returnParams.forEach(otherReq::param);
        mockMvc.perform(otherReq).andExpect(status().isForbidden());

        // 3. Invalid signature -> 400
        Map<String, String> badSigReturn = new TreeMap<>(returnParams);
        badSigReturn.put("vnp_SecureHash", "tampered");
        MockHttpServletRequestBuilder badSigReq = get("/api/v1/payments/vnpay/return-verify")
            .header("Authorization", "Bearer " + customerToken);
        badSigReturn.forEach(badSigReq::param);
        mockMvc.perform(badSigReq).andExpect(status().isBadRequest());

        // 4. Unknown txnRef -> 404
        Map<String, String> unknownReturn = buildSignedParams(
            "VNP_NOT_FOUND_" + UUID.randomUUID().toString().substring(0, 6), 15000000L, "00", "00", "14099013"
        );
        MockHttpServletRequestBuilder unknownReq = get("/api/v1/payments/vnpay/return-verify")
            .header("Authorization", "Bearer " + customerToken);
        unknownReturn.forEach(unknownReq::param);
        mockMvc.perform(unknownReq).andExpect(status().isNotFound());

        // 5. Valid signature before IPN -> returns pendingConfirmation=true, paymentConfirmed=false, DB NOT PAID
        for (int i = 0; i < 2; i++) {
            MockHttpServletRequestBuilder validReq = get("/api/v1/payments/vnpay/return-verify")
                .header("Authorization", "Bearer " + customerToken);
            returnParams.forEach(validReq::param);
            mockMvc.perform(validReq)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.txnRef").value(fixture.tx().getTxnRef()))
                .andExpect(jsonPath("$.data.transactionStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.paymentConfirmed").value(false))
                .andExpect(jsonPath("$.data.pendingConfirmation").value(true));
        }

        // Verify DB remained untouched (NOT PAID)
        assertThat(transactionRepository.findById(fixture.tx().getId()).orElseThrow().getStatus())
            .isEqualTo(PaymentTransactionStatus.PENDING);
        assertThat(paymentRepository.findById(fixture.p1().getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // 6. After IPN confirms -> return-verify reflects SUCCEEDED
        performSignedGet("/api/v1/payments/vnpay/ipn", returnParams)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.RspCode").value("00"));

        MockHttpServletRequestBuilder postIpnReq = get("/api/v1/payments/vnpay/return-verify")
            .header("Authorization", "Bearer " + customerToken);
        returnParams.forEach(postIpnReq::param);
        mockMvc.perform(postIpnReq)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.transactionStatus").value("SUCCEEDED"))
            .andExpect(jsonPath("$.data.paymentConfirmed").value(true))
            .andExpect(jsonPath("$.data.pendingConfirmation").value(false));
    }

    private MockHttpServletRequestBuilder performBuilder(String path, Map<String, String> params) {
        MockHttpServletRequestBuilder builder = get(path);
        params.forEach(builder::param);
        return builder;
    }

    private org.springframework.test.web.servlet.ResultActions performSignedGet(String path, Map<String, String> params)
        throws Exception {
        return mockMvc.perform(performBuilder(path, params));
    }

    private Map<String, String> baseParams(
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
        params.put("vnp_PayDate", "20261201023000");
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TmnCode", vnPayProperties.getTmnCode());
        params.put("vnp_TransactionNo", transactionNo);
        params.put("vnp_TransactionStatus", transactionStatus);
        params.put("vnp_TxnRef", txnRef);
        return params;
    }

    private void signParams(Map<String, String> params) {
        String hash = vnPaySigner.sign(params, vnPayProperties.getHashSecret());
        params.put("vnp_SecureHash", hash);
    }

    private Map<String, String> buildSignedParams(
        String txnRef,
        long vnpAmount,
        String responseCode,
        String transactionStatus,
        String transactionNo
    ) {
        Map<String, String> params = baseParams(txnRef, vnpAmount, responseCode, transactionStatus, transactionNo);
        signParams(params);
        return params;
    }

    private Fixture createMultiStoreFixture(
        BigDecimal amount1,
        BigDecimal amount2,
        PaymentTransactionStatus txStatus,
        LocalDateTime expiresAt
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
            .email("vnpay-ipn-" + roleName.toLowerCase() + "-" + suffix + "@test.com")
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
            .storeName("Store " + suffix)
            .slug("store-" + suffix)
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
