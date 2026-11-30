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
import com.smartshop.modules.cart.entity.Cart;
import com.smartshop.modules.cart.entity.CartItem;
import com.smartshop.modules.cart.repository.CartItemRepository;
import com.smartshop.modules.cart.repository.CartRepository;
import com.smartshop.modules.order.entity.Order;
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
import com.smartshop.modules.payment.entity.PaymentTransaction;
import com.smartshop.modules.payment.entity.PaymentTransactionItem;
import com.smartshop.modules.payment.entity.PaymentTransactionStatus;
import com.smartshop.modules.payment.repository.PaymentTransactionItemRepository;
import com.smartshop.modules.payment.repository.PaymentTransactionRepository;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class VnPayInitiationIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private CartRepository cartRepository;
    @Autowired private CartItemRepository cartItemRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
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

    private ProductVariant createVariant(Store store, BigDecimal price, int stock) {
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

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    @Test
    void shouldCheckoutWithVnPayAndInitiateMultiStoreTransactionSafely() throws Exception {
        User customer1 = createUser("CUSTOMER");
        User customer2 = createUser("CUSTOMER");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");
        Store store1 = createStore(seller1, "VNPay Store 1");
        Store store2 = createStore(seller2, "VNPay Store 2");

        ProductVariant v1 = createVariant(store1, new BigDecimal("100000.00"), 10);
        ProductVariant v2 = createVariant(store2, new BigDecimal("200000.00"), 10);
        CartItem ci1 = addToCart(customer1, v1, 2); // 200k + 25k ship = 225k
        CartItem ci2 = addToCart(customer1, v2, 1); // 200k + 25k ship = 225k

        String c1Token = tokenFor(customer1, "CUSTOMER");
        String c2Token = tokenFor(customer2, "CUSTOMER");

        // 1. Checkout with VNPAY -> creates Order + 2 SellerOrders + 2 VNPAY PENDING Payments
        String checkoutResp = mockMvc.perform(post("/api/v1/orders")
                .header("Authorization", "Bearer " + c1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "cartItemIds": [%d, %d],
                      "recipientName": "Nguyen Van A",
                      "recipientPhone": "0909123456",
                      "shippingProvince": "HCM",
                      "shippingWard": "Ben Nghe",
                      "shippingAddress": "123 Le Loi",
                      "paymentMethod": "VNPAY"
                    }
                    """.formatted(ci1.getId(), ci2.getId())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.totalAmount").value(450000.00))
            .andExpect(jsonPath("$.data.sellerOrders[0].payment.paymentMethod").value("VNPAY"))
            .andExpect(jsonPath("$.data.sellerOrders[0].payment.paymentStatus").value("PENDING"))
            .andExpect(jsonPath("$.data.sellerOrders[1].payment.paymentMethod").value("VNPAY"))
            .andReturn().getResponse().getContentAsString();

        int idIdx = checkoutResp.indexOf("\"id\":") + 5;
        Long orderId = Long.parseLong(checkoutResp.substring(idIdx, checkoutResp.indexOf(",", idIdx)).trim());

        // 2. Another customer cannot initiate payment for customer1's order
        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + c2Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderId + "}"))
            .andExpect(status().isForbidden());

        // 3. Customer1 initiates VNPay payment -> 1 transaction (450k) + 2 items (225k + 225k)
        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + c1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderId + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.amount").value(450000.00))
            .andExpect(jsonPath("$.data.txnRef").isNotEmpty())
            .andExpect(jsonPath("$.data.paymentUrl").value(org.hamcrest.Matchers.containsString("vnp_Amount=45000000")))
            .andExpect(jsonPath("$.data.paymentUrl").value(org.hamcrest.Matchers.containsString("vnp_SecureHash=")))
            .andExpect(jsonPath("$.data.expiresAt").isNotEmpty());

        List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderId);
        assertThat(txs).hasSize(1);
        assertThat(txs.get(0).getStatus()).isEqualTo(PaymentTransactionStatus.PENDING);

        List<PaymentTransactionItem> items = transactionItemRepository.findByTransactionIdOrderByIdAsc(txs.get(0).getId());
        assertThat(items).hasSize(2);
        BigDecimal sumAllocated = items.stream()
            .map(PaymentTransactionItem::getAllocatedAmount)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(sumAllocated).isEqualByComparingTo("450000.00");

        // 4. Repeat initiation while PENDING must fail with 409 PAYMENT_TRANSACTION_PENDING
        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + c1Token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderId + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_TRANSACTION_PENDING"));
    }

    @Test
    void shouldRejectVnPayInitiationForCodCancelledOrPaidOrders() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        Store store = createStore(seller, "COD Store");
        ProductVariant variant = createVariant(store, new BigDecimal("100000.00"), 10);
        CartItem ci = addToCart(customer, variant, 1);

        String cToken = tokenFor(customer, "CUSTOMER");

        // Default checkout (no paymentMethod) -> COD
        String codResp = mockMvc.perform(post("/api/v1/orders")
                .header("Authorization", "Bearer " + cToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "cartItemIds": [%d],
                      "recipientName": "Nguyen Van B",
                      "recipientPhone": "0909123456",
                      "shippingProvince": "HCM",
                      "shippingWard": "Ben Nghe",
                      "shippingAddress": "123 Le Loi"
                    }
                    """.formatted(ci.getId())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.sellerOrders[0].payment.paymentMethod").value("COD"))
            .andReturn().getResponse().getContentAsString();

        int idIdx = codResp.indexOf("\"id\":") + 5;
        Long codOrderId = Long.parseLong(codResp.substring(idIdx, codResp.indexOf(",", idIdx)).trim());

        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + cToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + codOrderId + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAYMENT_METHOD"));
    }

    @Test
    void shouldRejectMultiStoreOrderWhenAnyActivePaymentIsMissingNonVnPayOrPaidAndIgnoreSpoofedForwardedHeader() throws Exception {
        User customer = createUser("CUSTOMER");
        User s1User = createUser("SELLER");
        User s2User = createUser("SELLER");
        Store store1 = createStore(s1User, "Safe Store 1");
        Store store2 = createStore(s2User, "Safe Store 2");
        String token = tokenFor(customer, "CUSTOMER");

        // Case A: Missing payment on one active SellerOrder -> 409 PAYMENT_RECORD_MISSING
        Order orderMissing = createMultiStoreOrderShell(customer, "ORD-MISS");
        SellerOrder m1 = createSellerOrderRow(orderMissing, store1, new BigDecimal("125000.00"), SellerOrderStatus.PENDING);
        createSellerOrderRow(orderMissing, store2, new BigDecimal("225000.00"), SellerOrderStatus.PENDING);
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(m1).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("125000.00")).paymentStatus(PaymentStatus.PENDING).build());

        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderMissing.getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("PAYMENT_RECORD_MISSING"));
        assertThat(transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderMissing.getId())).isEmpty();

        // Case B: One active Payment is COD -> 409 INVALID_PAYMENT_METHOD
        Order orderMixed = createMultiStoreOrderShell(customer, "ORD-MIX");
        SellerOrder x1 = createSellerOrderRow(orderMixed, store1, new BigDecimal("125000.00"), SellerOrderStatus.PENDING);
        SellerOrder x2 = createSellerOrderRow(orderMixed, store2, new BigDecimal("225000.00"), SellerOrderStatus.PENDING);
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(x1).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("125000.00")).paymentStatus(PaymentStatus.PENDING).build());
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(x2).paymentMethod(PaymentMethod.COD).amount(new BigDecimal("225000.00")).paymentStatus(PaymentStatus.PENDING).build());

        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderMixed.getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAYMENT_METHOD"));
        assertThat(transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderMixed.getId())).isEmpty();

        // Case C: One active Payment is already PAID -> 409 INVALID_PAYMENT_STATE
        Order orderPaid = createMultiStoreOrderShell(customer, "ORD-PAID");
        SellerOrder p1 = createSellerOrderRow(orderPaid, store1, new BigDecimal("125000.00"), SellerOrderStatus.PENDING);
        SellerOrder p2 = createSellerOrderRow(orderPaid, store2, new BigDecimal("225000.00"), SellerOrderStatus.PENDING);
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(p1).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("125000.00")).paymentStatus(PaymentStatus.PENDING).build());
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(p2).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("225000.00")).paymentStatus(PaymentStatus.PAID).build());

        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderPaid.getId() + "}"))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_PAYMENT_STATE"));
        assertThat(transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderPaid.getId())).isEmpty();

        // Case D: One SellerOrder CANCELLED, remaining active SellerOrder allocated in full + spoofed X-Forwarded-For ignored
        Order orderPartial = createMultiStoreOrderShell(customer, "ORD-PART");
        SellerOrder c1 = createSellerOrderRow(orderPartial, store1, new BigDecimal("125000.00"), SellerOrderStatus.CANCELLED);
        SellerOrder c2 = createSellerOrderRow(orderPartial, store2, new BigDecimal("225000.00"), SellerOrderStatus.PENDING);
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(c1).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("125000.00")).paymentStatus(PaymentStatus.CANCELLED).build());
        paymentRepository.saveAndFlush(Payment.builder()
            .sellerOrder(c2).paymentMethod(PaymentMethod.VNPAY).amount(new BigDecimal("225000.00")).paymentStatus(PaymentStatus.PENDING).build());

        mockMvc.perform(post("/api/v1/payments/vnpay/create")
                .header("Authorization", "Bearer " + token)
                .header("X-Forwarded-For", "203.0.113.99")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"orderId\":" + orderPartial.getId() + "}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.amount").value(225000.00))
            .andExpect(jsonPath("$.data.paymentUrl").value(org.hamcrest.Matchers.containsString("vnp_IpAddr=127.0.0.1")))
            .andExpect(jsonPath("$.data.paymentUrl").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("203.0.113.99"))));

        List<PaymentTransaction> partialTxs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(orderPartial.getId());
        assertThat(partialTxs).hasSize(1);
        List<PaymentTransactionItem> partialItems = transactionItemRepository.findByTransactionIdOrderByIdAsc(partialTxs.get(0).getId());
        assertThat(partialItems).hasSize(1);
        assertThat(partialItems.get(0).getSellerOrder().getId()).isEqualTo(c2.getId());
        assertThat(partialItems.get(0).getAllocatedAmount()).isEqualByComparingTo("225000.00");
    }

    private Order createMultiStoreOrderShell(User customer, String prefix) {
        return orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode(prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
            .recipientName("Test")
            .recipientPhone("0909123456")
            .shippingProvince("HCM")
            .shippingWard("Ben Nghe")
            .shippingAddress("123 Le Loi")
            .subtotal(new BigDecimal("300000.00"))
            .shippingFee(new BigDecimal("50000.00"))
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("350000.00"))
            .orderStatus(OrderStatus.PENDING)
            .build());
    }

    private SellerOrder createSellerOrderRow(Order parent, Store store, BigDecimal total, SellerOrderStatus status) {
        return sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(parent)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
            .subtotal(total.subtract(new BigDecimal("25000.00")))
            .shippingFee(new BigDecimal("25000.00"))
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(total)
            .status(status)
            .build());
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void shouldPreventDuplicatePendingTransactionsUnderConcurrentRequests() throws Exception {
        final Long[] ids = new Long[4]; // [orderId, sellerOrderId, paymentId, storeId]
        final String[] tokenHolder = new String[1];

        transactionTemplate.executeWithoutResult(status -> {
            User customer = createUser("CUSTOMER");
            User seller = createUser("SELLER");
            Store store = createStore(seller, "Concurrent VNPay Store");
            Order order = orderRepository.saveAndFlush(Order.builder()
                .user(customer)
                .orderCode("ORD-C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .recipientName("Concurrent")
                .recipientPhone("0909123456")
                .shippingProvince("HCM")
                .shippingWard("Ben Nghe")
                .shippingAddress("123 Le Loi")
                .subtotal(new BigDecimal("100000.00"))
                .shippingFee(new BigDecimal("25000.00"))
                .discountAmount(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("125000.00"))
                .orderStatus(OrderStatus.PENDING)
                .build());
            SellerOrder so = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
                .order(order)
                .store(store)
                .sellerOrderCode("SO-C-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                .subtotal(new BigDecimal("100000.00"))
                .shippingFee(new BigDecimal("25000.00"))
                .discountAmount(BigDecimal.ZERO)
                .totalAmount(new BigDecimal("125000.00"))
                .status(SellerOrderStatus.PENDING)
                .build());
            Payment payment = paymentRepository.saveAndFlush(Payment.builder()
                .sellerOrder(so)
                .paymentMethod(PaymentMethod.VNPAY)
                .amount(new BigDecimal("125000.00"))
                .paymentStatus(PaymentStatus.PENDING)
                .build());

            ids[0] = order.getId();
            ids[1] = so.getId();
            ids[2] = payment.getId();
            ids[3] = store.getId();
            tokenHolder[0] = tokenFor(customer, "CUSTOMER");
        });

        try {
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch ready = new CountDownLatch(2);
            CountDownLatch start = new CountDownLatch(1);

            Callable<Integer> createCall = () -> {
                ready.countDown();
                start.await();
                return mockMvc.perform(post("/api/v1/payments/vnpay/create")
                        .header("Authorization", "Bearer " + tokenHolder[0])
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderId\":" + ids[0] + "}"))
                    .andReturn().getResponse().getStatus();
            };

            Future<Integer> f1 = pool.submit(createCall);
            Future<Integer> f2 = pool.submit(createCall);
            ready.await();
            start.countDown();

            List<Integer> statuses = List.of(f1.get(), f2.get());
            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
            assertThat(transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(ids[0])).hasSize(1);
            pool.shutdown();
        } finally {
            transactionTemplate.executeWithoutResult(status -> {
                List<PaymentTransaction> txs = transactionRepository.findByOrderIdOrderByCreatedAtDescIdDesc(ids[0]);
                for (PaymentTransaction tx : txs) {
                    transactionItemRepository.deleteAll(transactionItemRepository.findByTransactionIdOrderByIdAsc(tx.getId()));
                    transactionRepository.delete(tx);
                }
                paymentRepository.deleteById(ids[2]);
                sellerOrderRepository.deleteById(ids[1]);
                orderRepository.deleteById(ids[0]);
                storeRepository.deleteById(ids[3]);
            });
        }
    }
}
