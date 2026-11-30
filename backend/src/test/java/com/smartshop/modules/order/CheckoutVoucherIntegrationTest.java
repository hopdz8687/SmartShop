package com.smartshop.modules.order;

import com.smartshop.modules.cart.entity.Cart;
import com.smartshop.modules.cart.entity.CartItem;
import com.smartshop.modules.cart.repository.CartItemRepository;
import com.smartshop.modules.cart.repository.CartRepository;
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
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.repository.OrderRepository;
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
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
import com.smartshop.modules.voucher.repository.VoucherUsageRepository;
import com.smartshop.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class CheckoutVoucherIntegrationTest {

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
    private CategoryRepository categoryRepository;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductVariantRepository variantRepository;

    @Autowired
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SellerOrderRepository sellerOrderRepository;

    @Autowired
    private VoucherRepository voucherRepository;

    @Autowired
    private VoucherUsageRepository voucherUsageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private ObjectMapper objectMapper;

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
            .emailVerified(true)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private Store createStore(User seller, String name) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName(name)
            .slug("store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
    }

    private Category createCategory(String name) {
        return categoryRepository.saveAndFlush(Category.builder()
            .name(name)
            .slug("cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
    }

    private ProductVariant createVariant(Store store, Category cat, String name, BigDecimal price, int stock) {
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name(name)
            .slug("prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID().toString().substring(0, 8))
            .variantName("Standard")
            .price(price)
            .stockQuantity(stock)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
    }

    private CartItem addToCart(User customer, ProductVariant variant, int qty) {
        Cart cart = cartRepository.findByUserId(customer.getId())
            .orElseGet(() -> cartRepository.saveAndFlush(Cart.builder().user(customer).build()));
        return cartItemRepository.saveAndFlush(CartItem.builder()
            .cart(cart)
            .variant(variant)
            .quantity(qty)
            .build());
    }

    @Nested
    @Transactional
    class TransactionalVoucherCheckoutFlow {

        @Test
        void shouldPreviewAndCheckoutStackingStoreAndPlatformVouchersWithExactTotalsAndPayments() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String customerToken = tokenFor(customer, "CUSTOMER");

            User seller1 = createUser("SELLER");
            Store store1 = createStore(seller1, "Store 1");
            User seller2 = createUser("SELLER");
            Store store2 = createStore(seller2, "Store 2");
            Category cat = createCategory("Electronics");

            ProductVariant v1 = createVariant(store1, cat, "Phone", new BigDecimal("300000"), 10);
            ProductVariant v2 = createVariant(store2, cat, "Case", new BigDecimal("200000"), 10);
            CartItem item1 = addToCart(customer, v1, 1); // 300,000
            CartItem item2 = addToCart(customer, v2, 1); // 200,000

            LocalDateTime now = LocalDateTime.now();
            Voucher store1Voucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("S1PCT10_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("10% Store 1")
                .scopeType(VoucherScopeType.STORE)
                .store(store1)
                .discountType(VoucherDiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("10"))
                .maxDiscountAmount(new BigDecimal("25000")) // 10% of 300k = 30k -> capped at 25k
                .minOrderAmount(new BigDecimal("200000"))
                .usageLimit(5)
                .usageLimitPerUser(1)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            // Min order 500,000 checked against original orderSubtotal (500,000 >= 500,000)
            // Discount 47,500 applied on remaining 475,000 -> Store1 (275/475)*47500 = 27500, Store2 (200/475)*47500 = 20000
            Voucher platVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("PLAT_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Platform 47.5k")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("47500"))
                .minOrderAmount(new BigDecimal("500000"))
                .usageLimit(5)
                .usageLimitPerUser(1)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            long ordersBefore = orderRepository.count();
            long usagesBefore = voucherUsageRepository.count();

            // 1. Preview
            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + customerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "platformVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(item1.getId(), item2.getId(), platVoucher.getCode(), store1.getId(), store1Voucher.getCode())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.subtotal").value(500000))
                .andExpect(jsonPath("$.data.shippingFee").value(50000))
                .andExpect(jsonPath("$.data.discountAmount").value(72500))
                .andExpect(jsonPath("$.data.totalAmount").value(477500))
                .andExpect(jsonPath("$.data.appliedPlatformVoucher.discountAmount").value(47500))
                .andExpect(jsonPath("$.data.stores[0].storeDiscountAmount").value(25000))
                .andExpect(jsonPath("$.data.stores[0].platformDiscountAmount").value(27500))
                .andExpect(jsonPath("$.data.stores[0].totalAmount").value(272500))
                .andExpect(jsonPath("$.data.stores[1].platformDiscountAmount").value(20000))
                .andExpect(jsonPath("$.data.stores[1].totalAmount").value(205000));

            assertThat(orderRepository.count()).isEqualTo(ordersBefore);
            assertThat(voucherUsageRepository.count()).isEqualTo(usagesBefore);
            assertThat(voucherRepository.findById(store1Voucher.getId()).orElseThrow().getUsedCount()).isEqualTo(0);

            // 2. Actual Checkout
            MvcResult res = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + customerToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "recipientName": "Nguyen Van A",
                          "recipientPhone": "0909123456",
                          "shippingProvince": "Ho Chi Minh",
                          "shippingWard": "Ben Nghe",
                          "shippingAddress": "123 Le Loi",
                          "platformVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(item1.getId(), item2.getId(), platVoucher.getCode(), store1.getId(), store1Voucher.getCode())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subtotal").value(500000))
                .andExpect(jsonPath("$.data.shippingFee").value(50000))
                .andExpect(jsonPath("$.data.discountAmount").value(72500))
                .andExpect(jsonPath("$.data.totalAmount").value(477500))
                .andExpect(jsonPath("$.data.sellerOrders[0].discountAmount").value(52500))
                .andExpect(jsonPath("$.data.sellerOrders[0].totalAmount").value(272500))
                .andExpect(jsonPath("$.data.sellerOrders[0].payment.amount").value(272500))
                .andExpect(jsonPath("$.data.sellerOrders[1].discountAmount").value(20000))
                .andExpect(jsonPath("$.data.sellerOrders[1].totalAmount").value(205000))
                .andExpect(jsonPath("$.data.sellerOrders[1].payment.amount").value(205000))
                .andReturn();

            Long orderId = objectMapper.readTree(res.getResponse().getContentAsString()).path("data").path("id").asLong();
            List<VoucherUsage> usages = voucherUsageRepository.findByOrderId(orderId);
            assertThat(usages).hasSize(2);
            assertThat(usages).anyMatch(u -> u.getSellerOrder() != null && u.getVoucherCode().equals(store1Voucher.getCode()));
            assertThat(usages).anyMatch(u -> u.getSellerOrder() == null && u.getVoucherCode().equals(platVoucher.getCode()));
        }

        @Test
        void shouldAllocatePlatformRoundingRemainderToLastStoreAcrossThreeStores() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String token = tokenFor(customer, "CUSTOMER");
            Category cat = createCategory("Books");

            Store s1 = createStore(createUser("SELLER"), "S1");
            Store s2 = createStore(createUser("SELLER"), "S2");
            Store s3 = createStore(createUser("SELLER"), "S3");

            CartItem i1 = addToCart(customer, createVariant(s1, cat, "B1", new BigDecimal("100000"), 5), 1);
            CartItem i2 = addToCart(customer, createVariant(s2, cat, "B2", new BigDecimal("100000"), 5), 1);
            CartItem i3 = addToCart(customer, createVariant(s3, cat, "B3", new BigDecimal("100000"), 5), 1);

            LocalDateTime now = LocalDateTime.now();
            Voucher plat = voucherRepository.saveAndFlush(Voucher.builder()
                .code("ROUND_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("10k off 3 stores")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            // 10,000 / 3 = 3,333.33, 3,333.33, 3,333.34
            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d, %d],
                          "platformVoucherCode": "%s"
                        }
                        """.formatted(i1.getId(), i2.getId(), i3.getId(), plat.getCode())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.discountAmount").value(10000))
                .andExpect(jsonPath("$.data.totalAmount").value(365000))
                .andExpect(jsonPath("$.data.stores[0].platformDiscountAmount").value(3333.33))
                .andExpect(jsonPath("$.data.stores[1].platformDiscountAmount").value(3333.33))
                .andExpect(jsonPath("$.data.stores[2].platformDiscountAmount").value(3333.34));
        }

        @Test
        void shouldRejectShippingVoucherWrongStoreExpiredInactiveAndMinOrderNotMet() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String token = tokenFor(customer, "CUSTOMER");
            Store s1 = createStore(createUser("SELLER"), "S1");
            Store s2 = createStore(createUser("SELLER"), "S2");
            Category cat = createCategory("Misc");
            CartItem i1 = addToCart(customer, createVariant(s1, cat, "Item", new BigDecimal("100000"), 5), 1);

            LocalDateTime now = LocalDateTime.now();
            Voucher shipVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHIP_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Shipping")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher otherStoreVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("OTHER_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Store 2 only")
                .scopeType(VoucherScopeType.STORE)
                .store(s2)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher expired = voucherRepository.saveAndFlush(Voucher.builder()
                .code("EXP_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Expired")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusDays(2))
                .endAt(now.minusHours(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher inactive = voucherRepository.saveAndFlush(Voucher.builder()
                .code("INACT_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Inactive")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.INACTIVE)
                .createdByUser(admin)
                .build());

            Voucher minOrder = voucherRepository.saveAndFlush(Voucher.builder()
                .code("MIN500_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Min 500k")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(new BigDecimal("500000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "platformVoucherCode": "%s"}
                        """.formatted(i1.getId(), shipVoucher.getCode())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("UNSUPPORTED_VOUCHER_SCOPE"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]}
                        """.formatted(i1.getId(), s1.getId(), otherStoreVoucher.getCode())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_STORE_MISMATCH"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "platformVoucherCode": "%s"}
                        """.formatted(i1.getId(), expired.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_EXPIRED"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "platformVoucherCode": "%s"}
                        """.formatted(i1.getId(), inactive.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_INACTIVE"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "platformVoucherCode": "%s"}
                        """.formatted(i1.getId(), minOrder.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_MIN_ORDER_NOT_MET"));
        }

        @Test
        void shouldRollbackVoucherUsageAndCounterWhenCheckoutFails() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String token = tokenFor(customer, "CUSTOMER");
            Store s1 = createStore(createUser("SELLER"), "S1");
            Category cat = createCategory("Rollback");
            ProductVariant v1 = createVariant(s1, cat, "V1", new BigDecimal("100000"), 5);
            CartItem i1 = addToCart(customer, v1, 3);

            v1.setStockQuantity(1);
            variantRepository.saveAndFlush(v1);

            LocalDateTime now = LocalDateTime.now();
            Voucher plat = voucherRepository.saveAndFlush(Voucher.builder()
                .code("RB_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Rollback test")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            long usagesBefore = voucherUsageRepository.count();

            mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d],
                          "recipientName": "Tester",
                          "recipientPhone": "0909123456",
                          "shippingProvince": "HCM",
                          "shippingWard": "W1",
                          "shippingAddress": "Addr",
                          "platformVoucherCode": "%s"
                        }
                        """.formatted(i1.getId(), plat.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_STOCK"));

            assertThat(voucherUsageRepository.count()).isEqualTo(usagesBefore);
            assertThat(voucherRepository.findById(plat.getId()).orElseThrow().getUsedCount()).isEqualTo(0);
        }

        @Test
        void shouldReleaseStoreVoucherOnPartialCancelAndPlatformVoucherOnlyWhenAllCancelledKeepingSnapshots() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String token = tokenFor(customer, "CUSTOMER");
            Store s1 = createStore(createUser("SELLER"), "Cancel S1");
            Store s2 = createStore(createUser("SELLER"), "Cancel S2");
            Category cat = createCategory("Cancel");

            CartItem i1 = addToCart(customer, createVariant(s1, cat, "Item 1", new BigDecimal("200000"), 5), 1);
            CartItem i2 = addToCart(customer, createVariant(s2, cat, "Item 2", new BigDecimal("200000"), 5), 1);

            LocalDateTime now = LocalDateTime.now();
            Voucher storeVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("CS1_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Store 1 off")
                .scopeType(VoucherScopeType.STORE)
                .store(s1)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("20000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(5)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher platVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("CPLAT_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Platform off")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("38000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(5)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            MvcResult checkoutRes = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "recipientName": "Cancel User",
                          "recipientPhone": "0909123456",
                          "shippingProvince": "HCM",
                          "shippingWard": "W1",
                          "shippingAddress": "Addr",
                          "platformVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(i1.getId(), i2.getId(), platVoucher.getCode(), s1.getId(), storeVoucher.getCode())))
                .andExpect(status().isCreated())
                .andReturn();

            JsonNode data = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).path("data");
            Long orderId = data.path("id").asLong();
            Long so1Id = data.path("sellerOrders").get(0).path("id").asLong();
            Long so2Id = data.path("sellerOrders").get(1).path("id").asLong();

            // Cancel SellerOrder 1: STORE voucher released, PLATFORM voucher still APPLIED
            mockMvc.perform(put("/api/v1/seller-orders/" + so1Id + "/cancel")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"reason": "Change mind"}
                        """))
                .andExpect(status().isOk());

            assertThat(voucherRepository.findById(storeVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(0);
            assertThat(voucherRepository.findById(platVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(1);
            assertThat(voucherUsageRepository.findBySellerOrderId(so1Id).get(0).getStatus())
                .isEqualTo(VoucherUsageStatus.RELEASED);
            assertThat(voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(orderId, VoucherUsageStatus.APPLIED))
                .hasSize(1);

            // Repeated cancel must fail and not decrement further
            mockMvc.perform(put("/api/v1/seller-orders/" + so1Id + "/cancel")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"reason": "Duplicate"}
                        """))
                .andExpect(status().isConflict());
            assertThat(voucherRepository.findById(storeVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(0);

            // Cancel SellerOrder 2: now all SellerOrders cancelled -> PLATFORM voucher released
            mockMvc.perform(put("/api/v1/seller-orders/" + so2Id + "/cancel")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"reason": "Cancel rest"}
                        """))
                .andExpect(status().isOk());

            assertThat(voucherRepository.findById(platVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(0);
            assertThat(voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(orderId, VoucherUsageStatus.APPLIED))
                .isEmpty();

            // Snapshots remain immutable
            Order persistedOrder = orderRepository.findById(orderId).orElseThrow();
            SellerOrder persistedSo1 = sellerOrderRepository.findById(so1Id).orElseThrow();
            assertThat(persistedOrder.getDiscountAmount()).isEqualByComparingTo("58000.00");
            assertThat(persistedOrder.getTotalAmount()).isEqualByComparingTo("392000.00");
            assertThat(persistedSo1.getDiscountAmount()).isGreaterThan(BigDecimal.ZERO);
        }
    }

    @Test
    void shouldEnforceGlobalAndPerUserQuotaUnderConcurrentCheckoutsOnMariaDB() throws Exception {
        User admin = createUser("ADMIN");
        User customer1 = createUser("CUSTOMER");
        User customer2 = createUser("CUSTOMER");
        String token1 = tokenFor(customer1, "CUSTOMER");
        String token2 = tokenFor(customer2, "CUSTOMER");

        Store store = createStore(createUser("SELLER"), "Concurrent Store " + UUID.randomUUID());
        Category cat = createCategory("Concurrent Cat");
        ProductVariant variant = createVariant(store, cat, "Concurrent Item", new BigDecimal("100000"), 20);

        CartItem c1Item = addToCart(customer1, variant, 1);
        CartItem c2Item = addToCart(customer2, variant, 1);

        LocalDateTime now = LocalDateTime.now();
        // 1. Global quota = 1, two different customers race for the last slot
        Voucher globalOneVoucher = voucherRepository.saveAndFlush(Voucher.builder()
            .code("RACE1_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Global 1")
            .scopeType(VoucherScopeType.PLATFORM)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("10000"))
            .minOrderAmount(BigDecimal.ZERO)
            .usageLimit(1)
            .usageLimitPerUser(1)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(1))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            Callable<Integer> task1 = () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "cartItemIds": [%d],
                              "recipientName": "C1",
                              "recipientPhone": "0909111111",
                              "shippingProvince": "HCM",
                              "shippingWard": "W1",
                              "shippingAddress": "Addr 1",
                              "platformVoucherCode": "%s"
                            }
                            """.formatted(c1Item.getId(), globalOneVoucher.getCode())))
                    .andReturn().getResponse().getStatus();
            };

            Callable<Integer> task2 = () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token2)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "cartItemIds": [%d],
                              "recipientName": "C2",
                              "recipientPhone": "0909222222",
                              "shippingProvince": "HCM",
                              "shippingWard": "W1",
                              "shippingAddress": "Addr 2",
                              "platformVoucherCode": "%s"
                            }
                            """.formatted(c2Item.getId(), globalOneVoucher.getCode())))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> f1 = pool.submit(task1);
            Future<Integer> f2 = pool.submit(task2);
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<Integer> statuses = List.of(f1.get(15, TimeUnit.SECONDS), f2.get(15, TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(201, 409);
            assertThat(voucherRepository.findById(globalOneVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(1);

            // 2. Per-user quota = 1 (global = 10), same customer races two checkouts with two distinct variants
            ProductVariant variant2 = createVariant(store, cat, "Concurrent Item 2", new BigDecimal("100000"), 20);
            ProductVariant variant3 = createVariant(store, cat, "Concurrent Item 3", new BigDecimal("100000"), 20);
            CartItem userRace1 = addToCart(customer1, variant2, 1);
            CartItem userRace2 = addToCart(customer1, variant3, 1);
            Voucher perUserOneVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("USER1_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Per User 1")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(10)
                .usageLimitPerUser(1)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            CountDownLatch readyUser = new CountDownLatch(2);
            CountDownLatch startUser = new CountDownLatch(1);
            Future<Integer> uf1 = pool.submit(() -> {
                readyUser.countDown();
                startUser.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "cartItemIds": [%d],
                              "recipientName": "C1A",
                              "recipientPhone": "0909111111",
                              "shippingProvince": "HCM",
                              "shippingWard": "W1",
                              "shippingAddress": "Addr A",
                              "platformVoucherCode": "%s"
                            }
                            """.formatted(userRace1.getId(), perUserOneVoucher.getCode())))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> uf2 = pool.submit(() -> {
                readyUser.countDown();
                startUser.await(5, TimeUnit.SECONDS);
                return mockMvc.perform(post("/api/v1/orders")
                        .header("Authorization", "Bearer " + token1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                              "cartItemIds": [%d],
                              "recipientName": "C1B",
                              "recipientPhone": "0909111111",
                              "shippingProvince": "HCM",
                              "shippingWard": "W1",
                              "shippingAddress": "Addr B",
                              "platformVoucherCode": "%s"
                            }
                            """.formatted(userRace2.getId(), perUserOneVoucher.getCode())))
                    .andReturn().getResponse().getStatus();
            });
            assertThat(readyUser.await(5, TimeUnit.SECONDS)).isTrue();
            startUser.countDown();

            List<Integer> userStatuses = List.of(uf1.get(15, TimeUnit.SECONDS), uf2.get(15, TimeUnit.SECONDS));
            assertThat(userStatuses).containsExactlyInAnyOrder(201, 409);
            assertThat(voucherUsageRepository.countByVoucherIdAndUserIdAndStatus(
                perUserOneVoucher.getId(), customer1.getId(), VoucherUsageStatus.APPLIED
            )).isEqualTo(1L);
            assertThat(voucherRepository.findById(perUserOneVoucher.getId()).orElseThrow().getUsedCount()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }
}
