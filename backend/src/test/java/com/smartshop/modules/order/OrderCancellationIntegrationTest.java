package com.smartshop.modules.order;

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
class OrderCancellationIntegrationTest {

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
    private OrderRepository orderRepository;

    @Autowired
    private SellerOrderRepository sellerOrderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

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
            .slug("cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
        Product prod = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Prod-" + UUID.randomUUID().toString().substring(0, 6))
            .slug("prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(prod)
            .sku("SKU-" + UUID.randomUUID().toString().substring(0, 8))
            .variantName("Std")
            .price(new BigDecimal("100000"))
            .stockQuantity(stock)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
    }

    private Order createParentOrder(User customer, BigDecimal total) {
        return orderRepository.saveAndFlush(Order.builder()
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
            .orderStatus(OrderStatus.PENDING)
            .build());
    }

    private SellerOrder createChildOrder(
        Order parent,
        Store store,
        ProductVariant variant,
        int qty,
        SellerOrderStatus status,
        PaymentStatus paymentStatus
    ) {
        BigDecimal subtotal = variant.getPrice().multiply(BigDecimal.valueOf(qty));
        SellerOrder so = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(parent)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .subtotal(subtotal)
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(subtotal)
            .status(status)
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
            .amount(subtotal)
            .paymentStatus(paymentStatus)
            .build());

        return so;
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    @Test
    void customerShouldCancelPendingOrderRestoreStockOnceAndSyncParentToCancelled() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        Store store = createStore(seller, "Cancel Store");
        ProductVariant variant = createVariant(store, 5); // current stock 5

        Order parent = createParentOrder(customer, new BigDecimal("300000"));
        SellerOrder so = createChildOrder(
            parent, store, variant, 3, SellerOrderStatus.PENDING, PaymentStatus.PENDING
        );

        String custToken = tokenFor(customer, "CUSTOMER");

        // Cancel succeeds -> stock restored 5+3 = 8
        mockMvc.perform(put("/api/v1/seller-orders/" + so.getId() + "/cancel")
                .header("Authorization", "Bearer " + custToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"reason": "Changed my mind"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CANCELLED"))
            .andExpect(jsonPath("$.data.totalAmount").value(300000))
            .andExpect(jsonPath("$.data.payment.paymentStatus").value("CANCELLED"));

        assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(8);
        assertThat(orderRepository.findById(parent.getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.CANCELLED);

        SellerOrder savedSo = sellerOrderRepository.findById(so.getId()).orElseThrow();
        assertThat(savedSo.getCancellationReason()).isEqualTo("Changed my mind");
        assertThat(savedSo.getCancelledByUser().getId()).isEqualTo(customer.getId());

        // Repeat cancel must fail (409) and NOT restore stock a second time
        mockMvc.perform(put("/api/v1/seller-orders/" + so.getId() + "/cancel")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_ORDER_STATE"));

        assertThat(variantRepository.findById(variant.getId()).orElseThrow().getStockQuantity()).isEqualTo(8);
    }

    @Test
    void sellerShouldCancelConfirmedOrderAndPartialCancelShouldSyncParentOrder() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        Store store1 = createStore(seller1, "Store 1");
        ProductVariant v1 = createVariant(store1, 4);

        User seller2 = createUser("SELLER");
        Store store2 = createStore(seller2, "Store 2");
        ProductVariant v2 = createVariant(store2, 10);

        Order parent = createParentOrder(customer, new BigDecimal("400000"));
        SellerOrder so1 = createChildOrder(
            parent, store1, v1, 2, SellerOrderStatus.CONFIRMED, PaymentStatus.PENDING
        );
        SellerOrder so2 = createChildOrder(
            parent, store2, v2, 2, SellerOrderStatus.SHIPPED, PaymentStatus.PENDING
        );

        String seller1Token = tokenFor(seller1, "SELLER");

        // Seller1 cancels CONFIRMED order -> stock1 restored 4+2=6; Store2 untouched; parent becomes SHIPPED
        mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/cancel")
                .header("Authorization", "Bearer " + seller1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"reason": "Out of stock in warehouse"}
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("CANCELLED"));

        assertThat(variantRepository.findById(v1.getId()).orElseThrow().getStockQuantity()).isEqualTo(6);
        assertThat(variantRepository.findById(v2.getId()).orElseThrow().getStockQuantity()).isEqualTo(10);
        assertThat(sellerOrderRepository.findById(so2.getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.SHIPPED);
        assertThat(orderRepository.findById(parent.getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.SHIPPED);
    }

    @Test
    void shouldRejectPaidPaymentWrongStatusAndUnauthorizedActors() throws Exception {
        User customer1 = createUser("CUSTOMER");
        User customer2 = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        Store store1 = createStore(seller1, "Store Auth");
        User seller2 = createUser("SELLER");
        createStore(seller2, "Store Other");

        ProductVariant v = createVariant(store1, 5);
        Order parent = createParentOrder(customer1, new BigDecimal("200000"));

        SellerOrder confirmedSo = createChildOrder(
            parent, store1, v, 1, SellerOrderStatus.CONFIRMED, PaymentStatus.PENDING
        );
        SellerOrder processingSo = createChildOrder(
            createParentOrder(customer1, new BigDecimal("100000")),
            store1, v, 1, SellerOrderStatus.PROCESSING, PaymentStatus.PENDING
        );
        SellerOrder paidSo = createChildOrder(
            createParentOrder(customer1, new BigDecimal("100000")),
            store1, v, 1, SellerOrderStatus.PENDING, PaymentStatus.PAID
        );

        String cust1Token = tokenFor(customer1, "CUSTOMER");
        String cust2Token = tokenFor(customer2, "CUSTOMER");
        String seller1Token = tokenFor(seller1, "SELLER");
        String seller2Token = tokenFor(seller2, "SELLER");

        // Customer2 cannot cancel Customer1's order (403)
        mockMvc.perform(put("/api/v1/seller-orders/" + paidSo.getId() + "/cancel")
                .header("Authorization", "Bearer " + cust2Token))
            .andExpect(status().isForbidden());

        // Seller2 cannot cancel Seller1's order (403)
        mockMvc.perform(put("/api/v1/seller/orders/" + confirmedSo.getId() + "/cancel")
                .header("Authorization", "Bearer " + seller2Token))
            .andExpect(status().isForbidden());

        // Customer cannot cancel CONFIRMED order (409)
        mockMvc.perform(put("/api/v1/seller-orders/" + confirmedSo.getId() + "/cancel")
                .header("Authorization", "Bearer " + cust1Token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_ORDER_STATE"));

        // Seller cannot cancel PROCESSING order (409)
        mockMvc.perform(put("/api/v1/seller/orders/" + processingSo.getId() + "/cancel")
                .header("Authorization", "Bearer " + seller1Token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_ORDER_STATE"));

        // Cannot cancel order with PAID payment (409) — status & stock remain unchanged
        mockMvc.perform(put("/api/v1/seller-orders/" + paidSo.getId() + "/cancel")
                .header("Authorization", "Bearer " + cust1Token))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_ALREADY_PAID"));

        assertThat(sellerOrderRepository.findById(paidSo.getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PENDING);
        assertThat(variantRepository.findById(v.getId()).orElseThrow().getStockQuantity()).isEqualTo(5);
    }
}
