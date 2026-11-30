package com.smartshop.modules.returns;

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
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.returns.service.ReturnService;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.shipment.entity.ShippingProviderStatus;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.shipment.repository.ShippingProviderRepository;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class ReturnIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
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
    @Autowired private ShipmentRepository shipmentRepository;
    @Autowired private ShippingProviderRepository providerRepository;
    @Autowired private ReturnRequestRepository returnRequestRepository;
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

    private User createUser(String roleName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email(UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName("Test " + roleName)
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

    private Store createStore(User seller, String name) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName(name)
            .slug("store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
    }

    private ProductVariant createVariant(Store store, int stock) {
        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat-" + UUID.randomUUID().toString().substring(0, 6))
            .slug("cat-" + UUID.randomUUID().toString().substring(0, 6))
            .status(CategoryStatus.ACTIVE)
            .build());
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Product-" + UUID.randomUUID().toString().substring(0, 6))
            .slug("prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .variantName("Default")
            .sku("SKU-" + UUID.randomUUID().toString().substring(0, 8))
            .price(new BigDecimal("100000.00"))
            .stockQuantity(stock)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
    }

    private SellerOrder createDeliveredSellerOrder(
        User customer,
        Store store,
        ProductVariant variant,
        int qty,
        PaymentStatus paymentStatus,
        LocalDateTime deliveredAt
    ) {
        BigDecimal subtotal = variant.getPrice().multiply(BigDecimal.valueOf(qty));
        BigDecimal shippingFee = new BigDecimal("25000.00");
        BigDecimal discount = new BigDecimal("10000.00");
        BigDecimal total = subtotal.add(shippingFee).subtract(discount);

        Order parent = orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .recipientName("Recipient")
            .recipientPhone("0909123456")
            .shippingProvince("HCM")
            .shippingWard("Ben Nghe")
            .shippingAddress("123 Le Loi")
            .subtotal(subtotal)
            .shippingFee(shippingFee)
            .discountAmount(discount)
            .totalAmount(total)
            .orderStatus(OrderStatus.DELIVERED)
            .build());

        SellerOrder so = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(parent)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .subtotal(subtotal)
            .shippingFee(shippingFee)
            .discountAmount(discount)
            .totalAmount(total)
            .status(SellerOrderStatus.DELIVERED)
            .build());

        orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(so)
            .variant(variant)
            .productName(variant.getProduct().getName())
            .variantDescription(variant.getVariantName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(qty)
            .subtotal(subtotal)
            .build());

        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(so)
            .paymentMethod(PaymentMethod.COD)
            .amount(total)
            .paymentStatus(paymentStatus)
            .paidAt(paymentStatus == PaymentStatus.PAID ? deliveredAt : null)
            .build());

        shipmentRepository.saveAndFlush(Shipment.builder()
            .sellerOrder(so)
            .shipmentStatus(ShipmentStatus.DELIVERED)
            .shippedAt(deliveredAt.minusDays(2))
            .deliveredAt(deliveredAt)
            .build());

        return so;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private Long extractId(String json) {
        int start = json.indexOf("\"id\":") + 5;
        int end = json.indexOf(",", start);
        return Long.parseLong(json.substring(start, end).trim());
    }

    @Test
    void shouldCompleteFullReturnAndRefundLifecycleWithRestockAndMasking() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        User admin = createUser("ADMIN");
        Store store = createStore(seller, "Return Store");
        ProductVariant variant = createVariant(store, 10);
        ShippingProvider provider = providerRepository.findByStatusOrderByIdAsc(ShippingProviderStatus.ACTIVE)
            .stream().findFirst().orElseThrow();

        SellerOrder so = createDeliveredSellerOrder(
            customer, store, variant, 2, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(3)
        );

        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        // 1. Customer creates return request -> 201, refundAmount = subtotal(200k) - discount(10k) = 190k
        String createResp = mockMvc.perform(post("/api/v1/seller-orders/" + so.getId() + "/returns")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "reasonType": "DEFECTIVE",
                      "reasonDetail": "Product arrived damaged",
                      "refundBankName": "Vietcombank",
                      "refundBankAccount": "0123456789",
                      "refundAccountHolder": "NGUYEN VAN A"
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.status").value("REQUESTED"))
            .andExpect(jsonPath("$.data.refundAmount").value(190000.00))
            .andExpect(jsonPath("$.data.includeShippingFee").value(false))
            .andExpect(jsonPath("$.data.refundBankAccountMasked").value("******6789"))
            .andReturn().getResponse().getContentAsString();
        Long returnId = extractId(createResp);

        // Duplicate return request must fail (409)
        mockMvc.perform(post("/api/v1/seller-orders/" + so.getId() + "/returns")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"reasonType": "DEFECTIVE", "reasonDetail": "Duplicate"}
                    """))
            .andExpect(status().isConflict());

        // 2. Seller views detail (bank info masked/hidden for seller) and approves
        mockMvc.perform(get("/api/v1/seller/returns/" + returnId)
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.refundBankAccountMasked").doesNotExist());

        mockMvc.perform(put("/api/v1/seller/returns/" + returnId + "/approve")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"Approved for return\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("APPROVED"));

        // 3. Seller updates return shipment -> RETURN_SHIPPED (Backend sets returnShippedAt, ignoring any client timestamp)
        mockMvc.perform(put("/api/v1/seller/returns/" + returnId + "/ship-return")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "returnProviderId": %d,
                      "returnTrackingCode": "RET-TRK-001",
                      "returnShippedAt": "2020-01-01T00:00:00",
                      "note": "Pickup arranged"
                    }
                    """.formatted(provider.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RETURN_SHIPPED"))
            .andExpect(jsonPath("$.data.returnTrackingCode").value("RET-TRK-001"))
            .andExpect(jsonPath("$.data.returnShippedAt").isNotEmpty());

        ReturnRequest shippedRr = returnRequestRepository.findById(returnId).orElseThrow();
        assertThat(shippedRr.getReturnShippedAt().getYear()).isGreaterThanOrEqualTo(2026);

        // Customer cannot cancel after RETURN_SHIPPED
        mockMvc.perform(put("/api/v1/returns/" + returnId + "/cancel")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_RETURN_STATE"));

        // 4. Seller confirms receipt with restock=true -> stock increases 10 -> 12
        mockMvc.perform(put("/api/v1/seller/returns/" + returnId + "/receive")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"restock\": true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RETURN_RECEIVED"))
            .andExpect(jsonPath("$.data.restock").value(true));

        assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(12);

        // 5. Admin confirms refund including shipping fee (25k) -> 215k, Payment -> REFUNDED
        mockMvc.perform(put("/api/v1/admin/returns/" + returnId + "/refund")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "includeShippingFee": true,
                      "refundReference": "BANK-TX-999",
                      "note": "Refunded with shipping fee"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("REFUNDED"))
            .andExpect(jsonPath("$.data.includeShippingFee").value(true))
            .andExpect(jsonPath("$.data.refundAmount").value(215000.00))
            .andExpect(jsonPath("$.data.refundReference").value("BANK-TX-999"));

        assertThat(paymentRepository.findBySellerOrderId(so.getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.REFUNDED);

        // Repeat refund must fail (409)
        mockMvc.perform(put("/api/v1/admin/returns/" + returnId + "/refund")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict());
    }

    @Test
    void shouldEnforce15DayReturnWindow48HourDisputeWindowAndAdminOverride() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        User admin = createUser("ADMIN");
        Store store = createStore(seller, "Window Store");
        ProductVariant variant = createVariant(store, 5);
        ShippingProvider provider = providerRepository.findByStatusOrderByIdAsc(ShippingProviderStatus.ACTIVE)
            .stream().findFirst().orElseThrow();

        String custToken = tokenFor(customer, "CUSTOMER");
        String sellerToken = tokenFor(seller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        // Expired 15-day window (16 days ago)
        SellerOrder expiredSo = createDeliveredSellerOrder(
            customer, store, variant, 1, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(16)
        );
        mockMvc.perform(post("/api/v1/seller-orders/" + expiredSo.getId() + "/returns")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reasonType\":\"DEFECTIVE\",\"reasonDetail\":\"Too late\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("RETURN_WINDOW_EXPIRED"));

        // Valid order -> Seller rejects -> Customer disputes within 48h -> Admin resolves -> Admin receives with restock=false
        SellerOrder validSo = createDeliveredSellerOrder(
            customer, store, variant, 1, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(2)
        );
        String createResp = mockMvc.perform(post("/api/v1/seller-orders/" + validSo.getId() + "/returns")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reasonType\":\"WRONG_ITEM\",\"reasonDetail\":\"Wrong color\"}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long returnId = extractId(createResp);

        mockMvc.perform(put("/api/v1/seller/returns/" + returnId + "/reject")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"No unboxing video\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("REJECTED"));

        mockMvc.perform(put("/api/v1/returns/" + returnId + "/dispute")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Photo clearly shows wrong item\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("DISPUTED"));

        // Admin resolves dispute -> APPROVED with shipping fee
        mockMvc.perform(put("/api/v1/admin/returns/" + returnId + "/resolve-dispute")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"approved\":true,\"includeShippingFee\":true,\"note\":\"Admin approved\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("APPROVED"))
            .andExpect(jsonPath("$.data.includeShippingFee").value(true));

        mockMvc.perform(put("/api/v1/seller/returns/" + returnId + "/ship-return")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"returnProviderId\":%d,\"returnTrackingCode\":\"RET-ADMIN-1\"}".formatted(provider.getId())))
            .andExpect(status().isOk());

        // Admin receives override with restock=false -> stock stays 5
        mockMvc.perform(put("/api/v1/admin/returns/" + returnId + "/receive")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"restock\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("RETURN_RECEIVED"));

        assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(5);

        // Expired 48h dispute window
        SellerOrder lateDisputeSo = createDeliveredSellerOrder(
            customer, store, variant, 1, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(5)
        );
        String create2 = mockMvc.perform(post("/api/v1/seller-orders/" + lateDisputeSo.getId() + "/returns")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reasonType\":\"OTHER\",\"reasonDetail\":\"Changed mind\"}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long return2Id = extractId(create2);

        mockMvc.perform(put("/api/v1/seller/returns/" + return2Id + "/reject")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Not eligible\"}"))
            .andExpect(status().isOk());

        ReturnRequest rr2 = returnRequestRepository.findById(return2Id).orElseThrow();
        rr2.setRejectedAt(LocalDateTime.now(ReturnService.APP_ZONE).minusHours(49));
        returnRequestRepository.saveAndFlush(rr2);

        mockMvc.perform(put("/api/v1/returns/" + return2Id + "/dispute")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"Late dispute\"}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("DISPUTE_WINDOW_EXPIRED"));
    }

    @Test
    void shouldRejectRefundWhenPaymentNotPaidAndEnforceOwnershipAndMultiStoreIsolation() throws Exception {
        User customer1 = createUser("CUSTOMER");
        User customer2 = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");
        User admin = createUser("ADMIN");

        Store store1 = createStore(seller1, "Store 1");
        Store store2 = createStore(seller2, "Store 2");
        ProductVariant v1 = createVariant(store1, 5);
        ProductVariant v2 = createVariant(store2, 5);
        ShippingProvider provider = providerRepository.findByStatusOrderByIdAsc(ShippingProviderStatus.ACTIVE)
            .stream().findFirst().orElseThrow();

        // Payment is PENDING (not PAID yet)
        SellerOrder so1 = createDeliveredSellerOrder(
            customer1, store1, v1, 1, PaymentStatus.PENDING, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(1)
        );
        SellerOrder so2 = createDeliveredSellerOrder(
            customer1, store2, v2, 1, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(1)
        );

        String c1Token = tokenFor(customer1, "CUSTOMER");
        String c2Token = tokenFor(customer2, "CUSTOMER");
        String s1Token = tokenFor(seller1, "SELLER");
        String s2Token = tokenFor(seller2, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        // Customer2 cannot create return for Customer1's order
        mockMvc.perform(post("/api/v1/seller-orders/" + so1.getId() + "/returns")
                .header("Authorization", "Bearer " + c2Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reasonType\":\"DEFECTIVE\",\"reasonDetail\":\"Not mine\"}"))
            .andExpect(status().isForbidden());

        String r1Resp = mockMvc.perform(post("/api/v1/seller-orders/" + so1.getId() + "/returns")
                .header("Authorization", "Bearer " + c1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reasonType\":\"DEFECTIVE\",\"reasonDetail\":\"Broken\"}"))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long r1Id = extractId(r1Resp);

        // Seller2 cannot access or approve Store1's return
        mockMvc.perform(put("/api/v1/seller/returns/" + r1Id + "/approve")
                .header("Authorization", "Bearer " + s2Token))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/seller/returns/" + r1Id + "/approve")
                .header("Authorization", "Bearer " + s1Token))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/seller/returns/" + r1Id + "/ship-return")
                .header("Authorization", "Bearer " + s1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"returnProviderId\":%d,\"returnTrackingCode\":\"TRK-NP\"}".formatted(provider.getId())))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/seller/returns/" + r1Id + "/receive")
                .header("Authorization", "Bearer " + s1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"restock\":false}"))
            .andExpect(status().isOk());

        // Refund must fail because Payment is PENDING (not PAID)
        mockMvc.perform(put("/api/v1/admin/returns/" + r1Id + "/refund")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_NOT_PAID"));

        // Store2's SellerOrder & Payment remain completely unaffected
        assertThat(sellerOrderRepository.findById(so2.getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.DELIVERED);
        assertThat(paymentRepository.findBySellerOrderId(so2.getId()).orElseThrow().getPaymentStatus())
            .isEqualTo(PaymentStatus.PAID);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPreventDuplicateRestockAndRefundUnderConcurrentRequests() throws Exception {
        // Commit setup in separate transaction so 2 worker threads see the committed rows, then clean up
        final Long[] ids = new Long[5]; // [sellerOrderId, variantId, returnId, sellerId, adminId]
        final String[] tokens = new String[2]; // [sellerToken, adminToken]

        transactionTemplate.executeWithoutResult(status -> {
            User customer = createUser("CUSTOMER");
            User seller = createUser("SELLER");
            User admin = createUser("ADMIN");
            Store store = createStore(seller, "Concurrent Return Store");
            ProductVariant variant = createVariant(store, 10);
            ShippingProvider provider = providerRepository.findByStatusOrderByIdAsc(ShippingProviderStatus.ACTIVE)
                .stream().findFirst().orElseThrow();

            SellerOrder so = createDeliveredSellerOrder(
                customer, store, variant, 3, PaymentStatus.PAID, LocalDateTime.now(ReturnService.APP_ZONE).minusDays(1)
            );
            ReturnRequest rr = returnRequestRepository.saveAndFlush(ReturnRequest.builder()
                .returnCode("RET-CONC-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .sellerOrder(so)
                .customer(customer)
                .store(store)
                .reasonType(com.smartshop.modules.returns.entity.ReturnReasonType.DEFECTIVE)
                .reasonDetail("Concurrent test")
                .refundAmount(new BigDecimal("290000.00"))
                .status(ReturnRequestStatus.RETURN_SHIPPED)
                .returnProvider(provider)
                .returnTrackingCode("CONC-TRK")
                .returnShippedAt(LocalDateTime.now(ReturnService.APP_ZONE))
                .build());

            ids[0] = so.getId();
            ids[1] = variant.getId();
            ids[2] = rr.getId();
            ids[3] = seller.getId();
            ids[4] = admin.getId();
            tokens[0] = tokenFor(seller, "SELLER");
            tokens[1] = tokenFor(admin, "ADMIN");
        });

        try {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            Callable<Integer> receiveCall = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(put("/api/v1/seller/returns/" + ids[2] + "/receive")
                        .header("Authorization", "Bearer " + tokens[0])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"restock\":true}"))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> f1 = pool.submit(receiveCall);
            Future<Integer> f2 = pool.submit(receiveCall);
            ready.await();
            start.countDown();

            List<Integer> receiveStatuses = List.of(f1.get(), f2.get());
            assertThat(receiveStatuses).containsExactlyInAnyOrder(200, 409);

            // Stock must increase by 3 ONCE (10 -> 13), never 16
            assertThat(variantRepository.findById(ids[1]).orElseThrow().getStockQuantity()).isEqualTo(13);

            // Concurrent refund calls
            CountDownLatch readyRefund = new CountDownLatch(2);
            CountDownLatch startRefund = new CountDownLatch(1);
            Callable<Integer> refundCall = () -> {
                readyRefund.countDown();
                startRefund.await();
                return mockMvc.perform(put("/api/v1/admin/returns/" + ids[2] + "/refund")
                        .header("Authorization", "Bearer " + tokens[1]))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> r1 = pool.submit(refundCall);
            Future<Integer> r2 = pool.submit(refundCall);
            readyRefund.await();
            startRefund.countDown();

            List<Integer> refundStatuses = List.of(r1.get(), r2.get());
            assertThat(refundStatuses).containsExactlyInAnyOrder(200, 409);
            pool.shutdown();
        } finally {
            // Clean up committed concurrency test data
            transactionTemplate.executeWithoutResult(status -> {
                returnRequestRepository.deleteById(ids[2]);
                SellerOrder so = sellerOrderRepository.findById(ids[0]).orElseThrow();
                Long orderId = so.getOrder().getId();
                Long storeId = so.getStore().getId();
                ProductVariant variant = variantRepository.findById(ids[1]).orElseThrow();
                Long productId = variant.getProduct().getId();
                Long catId = variant.getProduct().getCategory().getId();

                paymentRepository.findBySellerOrderId(ids[0]).ifPresent(paymentRepository::delete);
                shipmentRepository.findWithDetailsBySellerOrderId(ids[0]).ifPresent(shipmentRepository::delete);
                orderItemRepository.deleteAll(orderItemRepository.findBySellerOrderIdOrderByIdAsc(ids[0]));
                sellerOrderRepository.deleteById(ids[0]);
                orderRepository.deleteById(orderId);
                variantRepository.deleteById(ids[1]);
                productRepository.deleteById(productId);
                categoryRepository.deleteById(catId);
                storeRepository.deleteById(storeId);
            });
        }
    }
}
