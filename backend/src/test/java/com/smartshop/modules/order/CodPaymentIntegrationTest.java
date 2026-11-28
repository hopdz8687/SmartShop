package com.smartshop.modules.order;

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
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class CodPaymentIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SellerOrderRepository sellerOrderRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email(UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .emailVerified(false)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private Store createStore(User seller) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("COD Store")
            .slug("cod-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
    }

    private Payment createPayment(
        User customer,
        Store store,
        SellerOrderStatus soStatus,
        PaymentStatus paymentStatus
    ) {
        BigDecimal total = new BigDecimal("350000");
        Order order = orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .recipientName("Customer")
            .recipientPhone("0909123456")
            .shippingProvince("HCM")
            .shippingWard("W1")
            .shippingAddress("123 Street")
            .subtotal(total)
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(total)
            .orderStatus(OrderStatus.DELIVERED)
            .build());

        SellerOrder so = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .subtotal(total)
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(total)
            .status(soStatus)
            .build());

        return paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so)
            .paymentMethod(PaymentMethod.COD)
            .amount(total)
            .paymentStatus(paymentStatus)
            .build());
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    @Test
    void adminShouldMarkPendingCodPaymentPaidWhenDeliveredAndRejectRepeat() throws Exception {
        User admin = createUser("ADMIN", "Admin Collector");
        User customer = createUser("CUSTOMER", "Buyer");
        User seller = createUser("SELLER", "Seller");
        Store store = createStore(seller);

        Payment payment = createPayment(customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.PENDING);
        String adminToken = tokenFor(admin, "ADMIN");

        mockMvc.perform(put("/api/v1/admin/payments/" + payment.getId() + "/mark-paid")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"note": "Đã thu đủ tiền COD"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
            .andExpect(jsonPath("$.data.collectedBy").value("Admin Collector"))
            .andExpect(jsonPath("$.data.note").value("Đã thu đủ tiền COD"))
            .andExpect(jsonPath("$.data.paidAt").isNotEmpty());

        // Repeat mark-paid must fail (409)
        mockMvc.perform(put("/api/v1/admin/payments/" + payment.getId() + "/mark-paid")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_ALREADY_PAID"));
    }

    @Test
    void shouldRejectWhenNotDeliveredOrInvalidPaymentStatesOrNotFound() throws Exception {
        User admin = createUser("ADMIN", "Admin Collector");
        User customer = createUser("CUSTOMER", "Buyer");
        User seller = createUser("SELLER", "Seller");
        Store store = createStore(seller);
        String adminToken = tokenFor(admin, "ADMIN");

        Payment shippedNotDelivered = createPayment(
            customer, store, SellerOrderStatus.SHIPPED, PaymentStatus.PENDING
        );
        Payment cancelledPayment = createPayment(
            customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.CANCELLED
        );
        Payment failedPayment = createPayment(
            customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.FAILED
        );
        Payment refundedPayment = createPayment(
            customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.REFUNDED
        );

        // SellerOrder not DELIVERED -> 409 ORDER_NOT_DELIVERED, payment remains PENDING
        mockMvc.perform(put("/api/v1/admin/payments/" + shippedNotDelivered.getId() + "/mark-paid")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_DELIVERED"));

        assertThat(paymentRepository.findById(shippedNotDelivered.getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PENDING);

        // CANCELLED / FAILED / REFUNDED -> 409 INVALID_PAYMENT_STATE
        for (Payment invalid : List.of(cancelledPayment, failedPayment, refundedPayment)) {
            mockMvc.perform(put("/api/v1/admin/payments/" + invalid.getId() + "/mark-paid")
                    .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INVALID_PAYMENT_STATE"));
        }

        // Nonexistent -> 404
        mockMvc.perform(put("/api/v1/admin/payments/999999/mark-paid")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_NOT_FOUND"));
    }

    @Test
    void shouldEnforceAdminOnlyAuthorization() throws Exception {
        User customer = createUser("CUSTOMER", "Buyer");
        User seller = createUser("SELLER", "Seller");
        Store store = createStore(seller);
        Payment payment = createPayment(customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.PENDING);

        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        mockMvc.perform(put("/api/v1/admin/payments/" + payment.getId() + "/mark-paid")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/payments/" + payment.getId() + "/mark-paid")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/payments/" + payment.getId() + "/mark-paid"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void adminShouldListPendingCodPaymentsWithSearchPaginationAndAuth() throws Exception {
        User customer = createUser("CUSTOMER", "Buyer Pending");
        User seller = createUser("SELLER", "Seller Pending");
        User admin = createUser("ADMIN", "Admin Pending");
        Store store = createStore(seller);

        Payment deliveredPending1 = createPayment(customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.PENDING);
        Payment deliveredPending2 = createPayment(customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.PENDING);
        Payment deliveredPaid = createPayment(customer, store, SellerOrderStatus.DELIVERED, PaymentStatus.PAID);
        Payment shippedPending = createPayment(customer, store, SellerOrderStatus.SHIPPED, PaymentStatus.PENDING);

        String adminToken = tokenFor(admin, "ADMIN");
        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");

        // Admin lists pending COD payments (newest first: deliveredPending2 before deliveredPending1)
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + adminToken)
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements", org.hamcrest.Matchers.greaterThanOrEqualTo(2)))
            .andExpect(jsonPath("$.data.content[0].id").value(deliveredPending2.getId()))
            .andExpect(jsonPath("$.data.content[1].id").value(deliveredPending1.getId()))
            .andExpect(jsonPath("$.data.content[0].paymentStatus").value("PENDING"))
            .andExpect(jsonPath("$.data.content[0].recipientName").value("Customer"));

        // Excluded states must not appear even when searched by sellerOrderCode
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", deliveredPaid.getSellerOrder().getSellerOrderCode()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(0));

        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", shippedPending.getSellerOrder().getSellerOrderCode()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(0));

        // Keyword search by sellerOrderCode
        String targetCode = deliveredPending1.getSellerOrder().getSellerOrderCode();
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", targetCode))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(deliveredPending1.getId()))
            .andExpect(jsonPath("$.data.content[0].sellerOrderCode").value(targetCode));

        // Role enforcement
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/admin/payments/pending"))
            .andExpect(status().isUnauthorized());
    }
}
