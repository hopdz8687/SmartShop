package com.smartshop.modules.catalog;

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
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class ProductMetricsIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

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
    private ReturnRequestRepository returnRequestRepository;

    @Autowired
    private ProductReviewRepository productReviewRepository;

    @MockitoBean
    private StorageProvider storageProvider;

    private MockMvc mockMvc;
    private String uniqueTag;
    private User customer;
    private Store store;
    private Product primaryProduct;
    private Product emptyProduct;
    private ProductVariant primaryVariant;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0, String.class));

        uniqueTag = "MetricTag-" + UUID.randomUUID().toString().substring(0, 8);

        User seller = createUser("seller");
        customer = createUser("customer");

        store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Metric Store " + uniqueTag)
            .slug("metric-store-" + uniqueTag.toLowerCase())
            .status(StoreStatus.ACTIVE)
            .build());

        Category category = categoryRepository.saveAndFlush(Category.builder()
            .name("Metric Cat " + uniqueTag)
            .slug("metric-cat-" + uniqueTag.toLowerCase())
            .status(CategoryStatus.ACTIVE)
            .build());

        primaryProduct = createProduct(category, uniqueTag + " Primary", "metric-primary-" + uniqueTag.toLowerCase());
        primaryVariant = createVariant(primaryProduct, "SKU-P-" + uniqueTag);

        emptyProduct = createProduct(category, uniqueTag + " Empty", "metric-empty-" + uniqueTag.toLowerCase());
        createVariant(emptyProduct, "SKU-E-" + uniqueTag);
    }

    @Test
    void productListingAndDetailComputeNetSoldCountAndVisibleRatings() throws Exception {
        // 1. DELIVERED without return -> +3
        OrderItem deliveredItem = createOrderItem(SellerOrderStatus.DELIVERED, 3);
        // 2. DELIVERED with RETURN_RECEIVED -> still counted (+2)
        OrderItem returnReceivedItem = createOrderItem(SellerOrderStatus.DELIVERED, 2);
        createReturnRequest(returnReceivedItem.getSellerOrder(), ReturnRequestStatus.RETURN_RECEIVED);
        // 3. DELIVERED with REQUESTED -> still counted (+1)
        OrderItem requestedReturnItem = createOrderItem(SellerOrderStatus.DELIVERED, 1);
        createReturnRequest(requestedReturnItem.getSellerOrder(), ReturnRequestStatus.REQUESTED);
        // 4. DELIVERED with REFUNDED -> excluded (0)
        OrderItem refundedItem = createOrderItem(SellerOrderStatus.DELIVERED, 5);
        createReturnRequest(refundedItem.getSellerOrder(), ReturnRequestStatus.REFUNDED);
        // 5. SHIPPED, PENDING, CANCELLED -> excluded (0)
        createOrderItem(SellerOrderStatus.SHIPPED, 4);
        createOrderItem(SellerOrderStatus.PENDING, 2);
        createOrderItem(SellerOrderStatus.CANCELLED, 7);

        // Expected net soldCount = 3 + 2 + 1 = 6

        // Reviews: VISIBLE (5, 4 -> avg 4.5, count 2); HIDDEN (1 -> excluded)
        createReview(deliveredItem, 5, ReviewStatus.VISIBLE);
        createReview(returnReceivedItem, 4, ReviewStatus.VISIBLE);
        createReview(requestedReturnItem, 1, ReviewStatus.HIDDEN);

        // Verify Product Detail for primaryProduct
        mockMvc.perform(get("/api/v1/products/{id}", primaryProduct.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.averageRating").value(4.5))
            .andExpect(jsonPath("$.data.reviewCount").value(2))
            .andExpect(jsonPath("$.data.soldCount").value(6));

        // Verify Product Detail for emptyProduct (no orders, no reviews)
        mockMvc.perform(get("/api/v1/products/{id}", emptyProduct.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.averageRating").value(0.0))
            .andExpect(jsonPath("$.data.reviewCount").value(0))
            .andExpect(jsonPath("$.data.soldCount").value(0));

        // Verify Product Listing batch aggregation (search by uniqueTag returns both products)
        mockMvc.perform(get("/api/v1/products/search")
                .param("keyword", uniqueTag)
                .param("size", "12"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content.length()").value(2))
            .andExpect(jsonPath("$.data.content[?(@.id == " + primaryProduct.getId() + ")].averageRating").value(4.5))
            .andExpect(jsonPath("$.data.content[?(@.id == " + primaryProduct.getId() + ")].reviewCount").value(2))
            .andExpect(jsonPath("$.data.content[?(@.id == " + primaryProduct.getId() + ")].soldCount").value(6))
            .andExpect(jsonPath("$.data.content[?(@.id == " + emptyProduct.getId() + ")].averageRating").value(0.0))
            .andExpect(jsonPath("$.data.content[?(@.id == " + emptyProduct.getId() + ")].reviewCount").value(0))
            .andExpect(jsonPath("$.data.content[?(@.id == " + emptyProduct.getId() + ")].soldCount").value(0));
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hashed")
            .fullName("Test " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private Product createProduct(Category category, String name, String slug) {
        return productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug(slug)
            .status(ProductStatus.ACTIVE)
            .build());
    }

    private ProductVariant createVariant(Product product, String sku) {
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .variantName("Default")
            .sku(sku)
            .price(new BigDecimal("100000.00"))
            .stockQuantity(50)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
    }

    private OrderItem createOrderItem(SellerOrderStatus status, int quantity) {
        Order order = orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 12))
            .recipientName("Buyer")
            .recipientPhone("0909123456")
            .shippingProvince("HCM")
            .shippingWard("Ward 1")
            .shippingAddress("123 Test St")
            .orderStatus(OrderStatus.DELIVERED)
            .build());

        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 12))
            .status(status)
            .build());

        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(primaryVariant)
            .productName(primaryProduct.getName())
            .sku(primaryVariant.getSku())
            .unitPrice(primaryVariant.getPrice())
            .quantity(quantity)
            .subtotal(primaryVariant.getPrice().multiply(BigDecimal.valueOf(quantity)))
            .build());
    }

    private void createReturnRequest(SellerOrder sellerOrder, ReturnRequestStatus status) {
        returnRequestRepository.saveAndFlush(ReturnRequest.builder()
            .returnCode("RET-" + UUID.randomUUID().toString().substring(0, 12))
            .sellerOrder(sellerOrder)
            .customer(customer)
            .store(store)
            .reasonType(ReturnReasonType.DEFECTIVE)
            .reasonDetail("Test return")
            .refundAmount(new BigDecimal("100000.00"))
            .status(status)
            .build());
    }

    private void createReview(OrderItem orderItem, int rating, ReviewStatus status) {
        productReviewRepository.saveAndFlush(ProductReview.builder()
            .user(customer)
            .product(primaryProduct)
            .orderItem(orderItem)
            .rating(rating)
            .comment("Test review")
            .status(status)
            .build());
    }
}
