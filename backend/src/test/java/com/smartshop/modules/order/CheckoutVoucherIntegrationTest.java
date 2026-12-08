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
import org.springframework.jdbc.core.JdbcTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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

    @Autowired
    private JdbcTemplate jdbcTemplate;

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
                .andExpect(jsonPath("$.errorCode").value("INVALID_VOUCHER_SCOPE"));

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

        @Test
        void shouldReturnAppliedVoucherSnapshotsInOrderDetailAndOrderListExcludingReleased() throws Exception {
            User admin = createUser("ADMIN");
            User customer = createUser("CUSTOMER");
            String token = tokenFor(customer, "CUSTOMER");
            Store s1 = createStore(createUser("SELLER"), "Detail S1");
            Store s2 = createStore(createUser("SELLER"), "Detail S2");
            Category cat = createCategory("Detail Cat");

            ProductVariant v1 = createVariant(s1, cat, "V1", new BigDecimal("200000"), 20);
            ProductVariant v2 = createVariant(s2, cat, "V2", new BigDecimal("300000"), 20);

            LocalDateTime now = LocalDateTime.now();
            Voucher storeVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("DET_S1_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Detail Store 20k")
                .scopeType(VoucherScopeType.STORE)
                .store(s1)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("20000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(10)
                .usageLimitPerUser(5)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher platVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("DET_PL_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Detail Plat 30k")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("30000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(10)
                .usageLimitPerUser(5)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            // Order 1: STORE voucher only
            CartItem o1Item = addToCart(customer, v1, 1);
            MvcResult o1Res = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d],
                          "recipientName": "U1", "recipientPhone": "0909111111",
                          "shippingProvince": "HCM", "shippingWard": "W1", "shippingAddress": "A1",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(o1Item.getId(), s1.getId(), storeVoucher.getCode())))
                .andExpect(status().isCreated())
                .andReturn();
            Long o1Id = objectMapper.readTree(o1Res.getResponse().getContentAsString()).path("data").path("id").asLong();

            mockMvc.perform(get("/api/v1/orders/" + o1Id)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(1))
                .andExpect(jsonPath("$.data.appliedVouchers[0].voucherCode").value(storeVoucher.getCode()))
                .andExpect(jsonPath("$.data.appliedVouchers[0].voucherName").value("Detail Store 20k"))
                .andExpect(jsonPath("$.data.appliedVouchers[0].scopeType").value("STORE"))
                .andExpect(jsonPath("$.data.appliedVouchers[0].storeId").value(s1.getId()))
                .andExpect(jsonPath("$.data.appliedVouchers[0].discountAmount").value(20000));

            // Order 2: PLATFORM voucher only
            CartItem o2Item = addToCart(customer, v2, 1);
            MvcResult o2Res = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d],
                          "recipientName": "U1", "recipientPhone": "0909111111",
                          "shippingProvince": "HCM", "shippingWard": "W1", "shippingAddress": "A2",
                          "platformVoucherCode": "%s"
                        }
                        """.formatted(o2Item.getId(), platVoucher.getCode())))
                .andExpect(status().isCreated())
                .andReturn();
            Long o2Id = objectMapper.readTree(o2Res.getResponse().getContentAsString()).path("data").path("id").asLong();

            mockMvc.perform(get("/api/v1/orders/" + o2Id)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(1))
                .andExpect(jsonPath("$.data.appliedVouchers[0].voucherCode").value(platVoucher.getCode()))
                .andExpect(jsonPath("$.data.appliedVouchers[0].scopeType").value("PLATFORM"))
                .andExpect(jsonPath("$.data.appliedVouchers[0].storeId").doesNotExist())
                .andExpect(jsonPath("$.data.appliedVouchers[0].discountAmount").value(30000));

            // Order 3: Stacking STORE + PLATFORM, then modify voucher discountValue to verify snapshot immutability
            CartItem o3Item1 = addToCart(customer, v1, 1);
            CartItem o3Item2 = addToCart(customer, v2, 1);
            MvcResult o3Res = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "recipientName": "U1", "recipientPhone": "0909111111",
                          "shippingProvince": "HCM", "shippingWard": "W1", "shippingAddress": "A3",
                          "platformVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(o3Item1.getId(), o3Item2.getId(), platVoucher.getCode(), s1.getId(), storeVoucher.getCode())))
                .andExpect(status().isCreated())
                .andReturn();
            JsonNode o3Data = objectMapper.readTree(o3Res.getResponse().getContentAsString()).path("data");
            Long o3Id = o3Data.path("id").asLong();
            Long o3So1Id = o3Data.path("sellerOrders").get(0).path("id").asLong();

            storeVoucher.setDiscountValue(new BigDecimal("99000"));
            voucherRepository.saveAndFlush(storeVoucher);

            mockMvc.perform(get("/api/v1/orders/" + o3Id)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(2))
                .andExpect(jsonPath("$.data.appliedVouchers[0].discountAmount").value(20000))
                .andExpect(jsonPath("$.data.appliedVouchers[1].discountAmount").value(30000));

            // Cancel o3So1Id -> STORE voucher becomes RELEASED and must no longer appear in appliedVouchers
            mockMvc.perform(put("/api/v1/seller-orders/" + o3So1Id + "/cancel")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"reason": "Cancel store 1"}
                        """))
                .andExpect(status().isOk());

            mockMvc.perform(get("/api/v1/orders/" + o3Id)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(1))
                .andExpect(jsonPath("$.data.appliedVouchers[0].voucherCode").value(platVoucher.getCode()));

            // Order 4: No voucher -> appliedVouchers is empty []
            CartItem o4Item = addToCart(customer, v1, 1);
            MvcResult o4Res = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d],
                          "recipientName": "U1", "recipientPhone": "0909111111",
                          "shippingProvince": "HCM", "shippingWard": "W1", "shippingAddress": "A4"
                        }
                        """.formatted(o4Item.getId())))
                .andExpect(status().isCreated())
                .andReturn();
            Long o4Id = objectMapper.readTree(o4Res.getResponse().getContentAsString()).path("data").path("id").asLong();

            mockMvc.perform(get("/api/v1/orders/" + o4Id)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(0));

            // Order List (/api/v1/orders/my) returns all 4 orders with accurate appliedVouchers
            mockMvc.perform(get("/api/v1/orders/my?page=0&size=10")
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(4))
                .andExpect(jsonPath("$.data.content[?(@.id == %d)].appliedVouchers.length()".formatted(o4Id)).value(0))
                .andExpect(jsonPath("$.data.content[?(@.id == %d)].appliedVouchers.length()".formatted(o3Id)).value(1))
                .andExpect(jsonPath("$.data.content[?(@.id == %d)].appliedVouchers.length()".formatted(o2Id)).value(1))
                .andExpect(jsonPath("$.data.content[?(@.id == %d)].appliedVouchers.length()".formatted(o1Id)).value(1));
        }

        @Test
        void shouldPreviewAndCheckoutWithShippingVouchers_fixedPercentageCappedCombinedAndAllocatedAcrossStores() throws Exception {
            User admin = createUser("ADMIN");
            User seller1 = createUser("SELLER");
            User seller2 = createUser("SELLER");
            User customer = createUser("CUSTOMER");

            Store s1 = createStore(seller1, "Ship Store 1");
            Store s2 = createStore(seller2, "Ship Store 2");
            Category cat = createCategory("Ship Cat");
            ProductVariant v1 = createVariant(s1, cat, "Ship Prod 1", new BigDecimal("200000"), 10);
            ProductVariant v2 = createVariant(s2, cat, "Ship Prod 2", new BigDecimal("100000"), 10);

            CartItem i1 = addToCart(customer, v1, 1); // 200k
            CartItem i2 = addToCart(customer, v2, 1); // 100k

            LocalDateTime now = LocalDateTime.now();

            // 1. SHIPPING FIXED_AMOUNT larger than total shipping fee -> capped at total shipping fee
            Voucher shipFixedCapped = voucherRepository.saveAndFlush(Voucher.builder()
                .code("FREESHIP_CAP_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Freeship 500k")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("500000"))
                .minOrderAmount(new BigDecimal("100000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            // 2. SHIPPING PERCENTAGE 50% max 25,000
            Voucher shipPercent = voucherRepository.saveAndFlush(Voucher.builder()
                .code("FREESHIP_PCT_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Freeship 50%")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.PERCENTAGE)
                .discountValue(new BigDecimal("50"))
                .maxDiscountAmount(new BigDecimal("25000"))
                .minOrderAmount(new BigDecimal("100000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            // 3. STORE + PLATFORM vouchers for combined checkout
            Voucher storeVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHOP20_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Shop 20k")
                .scopeType(VoucherScopeType.STORE)
                .store(s1)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("20000"))
                .minOrderAmount(new BigDecimal("100000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(seller1)
                .build());

            Voucher platVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("PLAT30_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Platform 30k")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("30000"))
                .minOrderAmount(new BigDecimal("200000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            String token = tokenFor(customer, "CUSTOMER");

            // Preview 1: FIXED_AMOUNT capped at shippingFee (HCM -> 22,000 x 2 = 44,000)
            MvcResult capPreviewRes = mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "shippingProvince": "Ho Chi Minh",
                          "shippingVoucherCode": "%s"
                        }
                        """.formatted(i1.getId(), i2.getId(), shipFixedCapped.getCode())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedShippingVoucher.voucherCode").value(shipFixedCapped.getCode()))
                .andExpect(jsonPath("$.data.appliedShippingVoucher.scopeType").value("SHIPPING"))
                .andReturn();
            JsonNode capPreview = objectMapper.readTree(capPreviewRes.getResponse().getContentAsString()).path("data");
            BigDecimal origShipping = capPreview.path("shippingFee").decimalValue();
            assertThat(capPreview.path("shippingDiscountAmount").decimalValue()).isEqualByComparingTo(origShipping);
            assertThat(capPreview.path("totalAmount").decimalValue()).isEqualByComparingTo("300000.00");

            // Preview 2: PERCENTAGE 50% capped at 25,000 + STORE 20k + PLATFORM 30k
            MvcResult pctPreviewRes = mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "shippingProvince": "Ho Chi Minh",
                          "platformVoucherCode": "%s",
                          "shippingVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(i1.getId(), i2.getId(), platVoucher.getCode(), shipPercent.getCode(), s1.getId(), storeVoucher.getCode())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedShippingVoucher.voucherCode").value(shipPercent.getCode()))
                .andExpect(jsonPath("$.data.appliedPlatformVoucher.voucherCode").value(platVoucher.getCode()))
                .andReturn();
            JsonNode pctPreview = objectMapper.readTree(pctPreviewRes.getResponse().getContentAsString()).path("data");
            BigDecimal expectedShipDiscount = origShipping.multiply(new BigDecimal("0.50"))
                .min(new BigDecimal("25000"))
                .setScale(2, java.math.RoundingMode.HALF_UP);
            assertThat(pctPreview.path("shippingDiscountAmount").decimalValue()).isEqualByComparingTo(expectedShipDiscount);
            assertThat(pctPreview.path("discountAmount").decimalValue())
                .isEqualByComparingTo(new BigDecimal("50000.00").add(expectedShipDiscount));

            // Checkout combined (SHIPPING + PLATFORM + STORE) across 2 stores
            MvcResult checkoutRes = mockMvc.perform(post("/api/v1/orders")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "cartItemIds": [%d, %d],
                          "recipientName": "Nguyen Van Ship",
                          "recipientPhone": "0909123456",
                          "shippingProvince": "Ho Chi Minh",
                          "shippingWard": "Ben Nghe",
                          "shippingAddress": "123 Le Loi",
                          "platformVoucherCode": "%s",
                          "shippingVoucherCode": "%s",
                          "storeVouchers": [{"storeId": %d, "voucherCode": "%s"}]
                        }
                        """.formatted(i1.getId(), i2.getId(), platVoucher.getCode(), shipPercent.getCode(), s1.getId(), storeVoucher.getCode())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.appliedVouchers.length()").value(3))
                .andReturn();

            JsonNode orderNode = objectMapper.readTree(checkoutRes.getResponse().getContentAsString()).path("data");
            Long orderId = orderNode.path("id").asLong();
            Order savedOrder = orderRepository.findById(orderId).orElseThrow();
            List<SellerOrder> children = sellerOrderRepository.findByOrderId(orderId);
            assertThat(children).hasSize(2);

            BigDecimal sumChildTotals = children.stream()
                .map(SellerOrder::getTotalAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal sumChildDiscounts = children.stream()
                .map(SellerOrder::getDiscountAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(savedOrder.getTotalAmount()).isEqualByComparingTo(sumChildTotals);
            assertThat(savedOrder.getDiscountAmount()).isEqualByComparingTo(sumChildDiscounts);
            assertThat(savedOrder.getShippingFee()).isEqualByComparingTo(origShipping);
            assertThat(children).allSatisfy(so -> assertThat(so.getTotalAmount()).isGreaterThanOrEqualTo(BigDecimal.ZERO));

            // Verify VoucherUsage for SHIPPING saved with sellerOrder = null and usedCount incremented
            List<VoucherUsage> orderLevelUsages = voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(
                orderId, VoucherUsageStatus.APPLIED
            );
            assertThat(orderLevelUsages).hasSize(2);
            assertThat(orderLevelUsages)
                .anyMatch(u -> u.getVoucherCode().equals(shipPercent.getCode())
                    && u.getDiscountAmount().compareTo(expectedShipDiscount) == 0);
            assertThat(voucherRepository.findById(shipPercent.getId()).orElseThrow().getUsedCount()).isEqualTo(1);

            // Order detail retains SHIPPING voucher snapshot
            mockMvc.perform(get("/api/v1/orders/" + orderId)
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appliedVouchers[?(@.scopeType == 'SHIPPING')].voucherCode").value(shipPercent.getCode()));

            // Cancel all SellerOrders -> SHIPPING voucher usage becomes RELEASED & usedCount decremented
            for (SellerOrder child : children) {
                mockMvc.perform(put("/api/v1/seller-orders/" + child.getId() + "/cancel")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {"reason": "Cancel all"}
                            """))
                    .andExpect(status().isOk());
            }

            assertThat(voucherUsageRepository.findByOrderIdAndSellerOrderIdIsNullAndStatus(
                orderId, VoucherUsageStatus.APPLIED
            )).isEmpty();
            assertThat(voucherRepository.findById(shipPercent.getId()).orElseThrow().getUsedCount()).isEqualTo(0);
        }

        @Test
        void shouldRejectInvalidShippingVouchers_minOrderNotMetExpiredNotStartedWrongScopeAndQuota() throws Exception {
            User admin = createUser("ADMIN");
            User seller = createUser("SELLER");
            User customer = createUser("CUSTOMER");

            Store s1 = createStore(seller, "Guard Store");
            Category cat = createCategory("Guard Cat");
            ProductVariant v1 = createVariant(s1, cat, "Guard Prod", new BigDecimal("100000"), 10);
            CartItem i1 = addToCart(customer, v1, 1); // 100k

            LocalDateTime now = LocalDateTime.now();

            Voucher minOrderHigh = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHIP_MIN_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Min 500k")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("15000"))
                .minOrderAmount(new BigDecimal("500000"))
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher expiredShip = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHIP_EXP_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Expired")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("15000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusDays(2))
                .endAt(now.minusMinutes(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher futureShip = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHIP_FUT_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Not started")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("15000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.plusHours(2))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher platVoucher = voucherRepository.saveAndFlush(Voucher.builder()
                .code("PLAT_WRONG_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Platform Wrong Scope")
                .scopeType(VoucherScopeType.PLATFORM)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("10000"))
                .minOrderAmount(BigDecimal.ZERO)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            Voucher exhaustedShip = voucherRepository.saveAndFlush(Voucher.builder()
                .code("SHIP_QUOTA_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
                .name("Exhausted")
                .scopeType(VoucherScopeType.SHIPPING)
                .discountType(VoucherDiscountType.FIXED_AMOUNT)
                .discountValue(new BigDecimal("15000"))
                .minOrderAmount(BigDecimal.ZERO)
                .usageLimit(1)
                .usedCount(1)
                .startAt(now.minusHours(1))
                .endAt(now.plusDays(1))
                .status(VoucherStatus.ACTIVE)
                .createdByUser(admin)
                .build());

            String token = tokenFor(customer, "CUSTOMER");

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "shippingVoucherCode": "%s"}
                        """.formatted(i1.getId(), minOrderHigh.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_MIN_ORDER_NOT_MET"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "shippingVoucherCode": "%s"}
                        """.formatted(i1.getId(), expiredShip.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_EXPIRED"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "shippingVoucherCode": "%s"}
                        """.formatted(i1.getId(), futureShip.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_NOT_STARTED"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "shippingVoucherCode": "%s"}
                        """.formatted(i1.getId(), platVoucher.getCode())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("INVALID_VOUCHER_SCOPE"));

            mockMvc.perform(post("/api/v1/orders/checkout-preview")
                    .header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {"cartItemIds": [%d], "shippingVoucherCode": "%s"}
                        """.formatted(i1.getId(), exhaustedShip.getCode())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("VOUCHER_USAGE_LIMIT_REACHED"));
        }
    }

    @Test
    void shouldEnforceGlobalAndPerUserQuotaUnderConcurrentCheckoutsOnMariaDB() throws Exception {
        User admin = createUser("ADMIN");
        User seller = createUser("SELLER");
        User customer1 = createUser("CUSTOMER");
        User customer2 = createUser("CUSTOMER");
        String token1 = tokenFor(customer1, "CUSTOMER");
        String token2 = tokenFor(customer2, "CUSTOMER");

        Store store = createStore(seller, "Concurrent Store " + UUID.randomUUID());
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

        List<Long> createdVoucherIds = new java.util.ArrayList<>(List.of(globalOneVoucher.getId()));
        List<Long> createdUserIds = List.of(admin.getId(), seller.getId(), customer1.getId(), customer2.getId());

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
            createdVoucherIds.add(perUserOneVoucher.getId());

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
            cleanupConcurrentTestData(store.getId(), cat.getId(), createdVoucherIds, createdUserIds);
        }
    }

    private void cleanupConcurrentTestData(
        Long storeId,
        Long categoryId,
        List<Long> voucherIds,
        List<Long> userIds
    ) {
        String userIn = userIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));
        String voucherIn = voucherIds.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(","));

        jdbcTemplate.execute("DELETE FROM voucher_usages WHERE voucher_id IN (" + voucherIn + ") OR user_id IN (" + userIn + ")");
        jdbcTemplate.update("DELETE FROM payments WHERE seller_order_id IN (SELECT id FROM seller_orders WHERE store_id = ?)", storeId);
        jdbcTemplate.update("DELETE FROM order_items WHERE seller_order_id IN (SELECT id FROM seller_orders WHERE store_id = ?)", storeId);
        jdbcTemplate.update("DELETE FROM seller_orders WHERE store_id = ?", storeId);
        jdbcTemplate.execute("DELETE FROM orders WHERE user_id IN (" + userIn + ")");
        jdbcTemplate.execute("DELETE FROM cart_items WHERE cart_id IN (SELECT id FROM carts WHERE user_id IN (" + userIn + "))");
        jdbcTemplate.execute("DELETE FROM carts WHERE user_id IN (" + userIn + ")");
        jdbcTemplate.execute("DELETE FROM vouchers WHERE id IN (" + voucherIn + ")");
        jdbcTemplate.update("DELETE FROM product_variants WHERE product_id IN (SELECT id FROM products WHERE store_id = ?)", storeId);
        jdbcTemplate.update("DELETE FROM products WHERE store_id = ?", storeId);
        jdbcTemplate.update("DELETE FROM categories WHERE id = ?", categoryId);
        jdbcTemplate.update("DELETE FROM stores WHERE id = ?", storeId);
        jdbcTemplate.execute("DELETE FROM user_roles WHERE user_id IN (" + userIn + ")");
        jdbcTemplate.execute("DELETE FROM users WHERE id IN (" + userIn + ")");
    }
}
