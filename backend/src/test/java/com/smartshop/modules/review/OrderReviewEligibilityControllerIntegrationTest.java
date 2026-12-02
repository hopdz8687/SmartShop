package com.smartshop.modules.review;

import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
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
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class OrderReviewEligibilityControllerIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JwtService jwtService;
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
    @Autowired private ReturnRequestRepository returnRequestRepository;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    private User createUser(String prefix, String roleName) {
        User user = userRepository.saveAndFlush(User.builder()
            .email(prefix + "-secret-" + UUID.randomUUID() + "@test.com")
            .passwordHash("super-secret-hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName)
            .orElseGet(() -> roleRepository.saveAndFlush(Role.builder().name(roleName).build()));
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

    private Store createStore(User seller) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("store-" + UUID.randomUUID())
            .status(StoreStatus.ACTIVE)
            .build());
    }

    private ProductVariant createVariant(Store store, String name) {
        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat " + UUID.randomUUID())
            .slug("cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name(name)
            .slug("prod-" + UUID.randomUUID())
            .status(ProductStatus.ACTIVE)
            .build());
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID())
            .variantName("Default")
            .price(new BigDecimal("100000.00"))
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
    }

    private Order createOrder(User customer) {
        return orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 12))
            .recipientName("Customer")
            .recipientPhone("0909000111")
            .shippingProvince("HCM")
            .shippingDistrict("Q1")
            .shippingWard("Ben Nghe")
            .shippingAddress("123 Le Loi")
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .orderStatus(OrderStatus.DELIVERED)
            .build());
    }

    private SellerOrder createSellerOrder(Order order, Store store, SellerOrderStatus status) {
        return sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + UUID.randomUUID().toString().substring(0, 12))
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .status(status)
            .build());
    }

    private OrderItem createOrderItem(SellerOrder sellerOrder, ProductVariant variant) {
        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(variant)
            .productName(variant.getProduct().getName())
            .variantDescription(variant.getVariantName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(1)
            .subtotal(variant.getPrice())
            .build());
    }

    private ReturnRequest createReturnRequest(User customer, SellerOrder sellerOrder, ReturnRequestStatus status) {
        return returnRequestRepository.saveAndFlush(ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 10))
            .sellerOrder(sellerOrder)
            .store(sellerOrder.getStore())
            .customer(customer)
            .reasonType(ReturnReasonType.DAMAGED_IN_TRANSIT)
            .reasonDetail("Detail")
            .status(status)
            .refundAmount(new BigDecimal("100000.00"))
            .build());
    }

    @Test
    void authAndOwnership_enforcesCustomerOnly_andRejectsOtherCustomerOrMissingOrder() throws Exception {
        User owner = createUser("owner", "CUSTOMER");
        User otherCustomer = createUser("other", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        User admin = createUser("admin", "ADMIN");

        Order order = createOrder(owner);

        // Guest -> 401
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId()))
            .andExpect(status().isUnauthorized());

        // SELLER & ADMIN -> 403
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                .header("Authorization", "Bearer " + tokenFor(seller, "SELLER")))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                .header("Authorization", "Bearer " + tokenFor(admin, "ADMIN")))
            .andExpect(status().isForbidden());

        // Other customer -> 404 ORDER_NOT_FOUND
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                .header("Authorization", "Bearer " + tokenFor(otherCustomer, "CUSTOMER")))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_FOUND"));

        // Non-existent order -> 404 ORDER_NOT_FOUND
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", 99999999L)
                .header("Authorization", "Bearer " + tokenFor(owner, "CUSTOMER")))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("ORDER_NOT_FOUND"));

        // Owner with empty sellerOrders -> 200 (safe empty list)
        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                .header("Authorization", "Bearer " + tokenFor(owner, "CUSTOMER")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.orderId").value(order.getId()))
            .andExpect(jsonPath("$.data.sellerOrders", hasSize(0)));
    }

    @Test
    void multiSellerOrderEligibility_andVisibleHiddenNonDelivered_andBoundedQueryCount() throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User s1User = createUser("s1", "SELLER");
        User s2User = createUser("s2", "SELLER");
        Store store1 = createStore(s1User);
        Store store2 = createStore(s2User);

        Order order = createOrder(customer);

        // SellerOrder 1: DELIVERED, has VISIBLE StoreReview, 3 OrderItems:
        // item1: no review -> canCreate=true
        // item2: VISIBLE ProductReview -> canCreate=false, canEdit=true, canDelete=true, lockReason=null
        // item3: HIDDEN ProductReview -> canCreate=false, canEdit=false, canDelete=true, lockReason=REVIEW_HIDDEN
        SellerOrder so1 = createSellerOrder(order, store1, SellerOrderStatus.DELIVERED);
        OrderItem item1 = createOrderItem(so1, createVariant(store1, "Prod 1"));
        OrderItem item2 = createOrderItem(so1, createVariant(store1, "Prod 2"));
        OrderItem item3 = createOrderItem(so1, createVariant(store1, "Prod 3"));

        StoreReview sr1 = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(so1).store(store1).user(customer).rating(5).status(ReviewStatus.VISIBLE).build());
        ProductReview pr2 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item2).product(item2.getVariant().getProduct()).user(customer).rating(4).status(ReviewStatus.VISIBLE).build());
        ProductReview pr3 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item3).product(item3.getVariant().getProduct()).user(customer).rating(2).status(ReviewStatus.HIDDEN).build());

        // SellerOrder 2: SHIPPED (not DELIVERED) -> store & product canCreate=false, lockReason=ORDER_NOT_DELIVERED
        SellerOrder so2 = createSellerOrder(order, store2, SellerOrderStatus.SHIPPED);
        OrderItem item4 = createOrderItem(so2, createVariant(store2, "Prod 4"));

        String token = tokenFor(customer, "CUSTOMER");
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(content().string(not(containsString(customer.getEmail()))))
            .andExpect(content().string(not(containsString("super-secret-hash"))))
            .andExpect(jsonPath("$.data.sellerOrders", hasSize(2)))
            // SellerOrder 1
            .andExpect(jsonPath("$.data.sellerOrders[0].sellerOrderId").value(so1.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canCreate").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canEdit").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canDelete").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.lockReason").value(nullValue()))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.reviewId").value(sr1.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.reviewStatus").value("VISIBLE"))
            .andExpect(jsonPath("$.data.sellerOrders[0].items", hasSize(3)))
            // Item 1 (no review)
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].orderItemId").value(item1.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canCreate").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canEdit").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canDelete").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.lockReason").value(nullValue()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.reviewId").value(nullValue()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.reviewStatus").value(nullValue()))
            // Item 2 (VISIBLE)
            .andExpect(jsonPath("$.data.sellerOrders[0].items[1].orderItemId").value(item2.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canCreate").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canEdit").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canDelete").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.reviewId").value(pr2.getId()))
            // Item 3 (HIDDEN)
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].orderItemId").value(item3.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.canCreate").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.canEdit").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.canDelete").value(true))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.lockReason").value("REVIEW_HIDDEN"))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.reviewId").value(pr3.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[0].items[2].productReview.reviewStatus").value("HIDDEN"))
            // SellerOrder 2 (SHIPPED)
            .andExpect(jsonPath("$.data.sellerOrders[1].sellerOrderId").value(so2.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[1].storeReview.canCreate").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[1].storeReview.lockReason").value("ORDER_NOT_DELIVERED"))
            .andExpect(jsonPath("$.data.sellerOrders[1].items[0].orderItemId").value(item4.getId()))
            .andExpect(jsonPath("$.data.sellerOrders[1].items[0].productReview.canCreate").value(false))
            .andExpect(jsonPath("$.data.sellerOrders[1].items[0].productReview.lockReason").value("ORDER_NOT_DELIVERED"));

        // Verify constant batch query count (no N+1 per SellerOrder or OrderItem)
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(9L);
    }

    @Test
    void returnRequestMatrix_locksCreateEditForActiveAndRefunded_keepsDelete_andUnlocksForRejectedAndCancelled()
        throws Exception {
        User customer = createUser("cust", "CUSTOMER");
        User seller = createUser("seller", "SELLER");
        Store store = createStore(seller);
        String token = tokenFor(customer, "CUSTOMER");

        // All 6 locking statuses must lock CREATE/EDIT, keep DELETE for existing reviews, and set REVIEW_LOCKED_BY_RETURN
        for (ReturnRequestStatus lockingStatus : List.of(
            ReturnRequestStatus.REQUESTED,
            ReturnRequestStatus.APPROVED,
            ReturnRequestStatus.DISPUTED,
            ReturnRequestStatus.RETURN_SHIPPED,
            ReturnRequestStatus.RETURN_RECEIVED,
            ReturnRequestStatus.REFUNDED
        )) {
            Order order = createOrder(customer);
            SellerOrder so = createSellerOrder(order, store, SellerOrderStatus.DELIVERED);
            OrderItem itemWithoutReview = createOrderItem(so, createVariant(store, "NoRev"));
            OrderItem itemWithReview = createOrderItem(so, createVariant(store, "WithRev"));

            storeReviewRepository.saveAndFlush(StoreReview.builder()
                .sellerOrder(so).store(store).user(customer).rating(5).status(ReviewStatus.VISIBLE).build());
            productReviewRepository.saveAndFlush(ProductReview.builder()
                .orderItem(itemWithReview).product(itemWithReview.getVariant().getProduct())
                .user(customer).rating(5).status(ReviewStatus.VISIBLE).build());

            createReturnRequest(customer, so, lockingStatus);

            mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                // StoreReview: existing VISIBLE + locked return -> canEdit=false, canDelete=true
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canCreate").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canEdit").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canDelete").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.lockReason").value("REVIEW_LOCKED_BY_RETURN"))
                // itemWithoutReview -> canCreate=false, canDelete=false
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].orderItemId").value(itemWithoutReview.getId()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canCreate").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canEdit").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canDelete").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.lockReason").value("REVIEW_LOCKED_BY_RETURN"))
                // itemWithReview -> canEdit=false, canDelete=true
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].orderItemId").value(itemWithReview.getId()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canCreate").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canEdit").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canDelete").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.lockReason").value("REVIEW_LOCKED_BY_RETURN"));
        }

        // REJECTED & CANCELLED do NOT lock CREATE/EDIT
        for (ReturnRequestStatus nonLockingStatus : List.of(
            ReturnRequestStatus.REJECTED,
            ReturnRequestStatus.CANCELLED
        )) {
            Order order = createOrder(customer);
            SellerOrder so = createSellerOrder(order, store, SellerOrderStatus.DELIVERED);
            OrderItem itemWithoutReview = createOrderItem(so, createVariant(store, "NoRev"));
            OrderItem itemWithReview = createOrderItem(so, createVariant(store, "WithRev"));

            productReviewRepository.saveAndFlush(ProductReview.builder()
                .orderItem(itemWithReview).product(itemWithReview.getVariant().getProduct())
                .user(customer).rating(4).status(ReviewStatus.VISIBLE).build());

            createReturnRequest(customer, so, nonLockingStatus);

            mockMvc.perform(get("/api/v1/orders/{orderId}/review-status", order.getId())
                    .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.canCreate").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].storeReview.lockReason").value(nullValue()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].orderItemId").value(itemWithoutReview.getId()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.canCreate").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[0].productReview.lockReason").value(nullValue()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].orderItemId").value(itemWithReview.getId()))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canCreate").value(false))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canEdit").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.canDelete").value(true))
                .andExpect(jsonPath("$.data.sellerOrders[0].items[1].productReview.lockReason").value(nullValue()));
        }
    }
}
