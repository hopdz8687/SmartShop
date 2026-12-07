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
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.ReviewReplyService;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class PublicReviewControllerIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkService mediaLinkService;
    @Autowired private ReviewReplyService reviewReplyService;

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

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-secret-" + UUID.randomUUID() + "@test.com")
            .passwordHash("super-secret-hash")
            .fullName("User " + prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private Store createStore(User seller, StoreStatus status) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Store " + UUID.randomUUID())
            .slug("store-" + UUID.randomUUID())
            .status(status)
            .build());
    }

    private Product createProduct(Store store) {
        Category cat = categoryRepository.saveAndFlush(Category.builder()
            .name("Cat " + UUID.randomUUID())
            .slug("cat-" + UUID.randomUUID())
            .status(CategoryStatus.ACTIVE)
            .build());
        return productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Prod " + UUID.randomUUID())
            .slug("prod-" + UUID.randomUUID())
            .status(ProductStatus.ACTIVE)
            .build());
    }

    private OrderItem createDeliveredOrderItem(User customer, Store store, Product product) {
        ProductVariant variant = variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID())
            .variantName("Default")
            .price(new BigDecimal("100000.00"))
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
        Order order = orderRepository.saveAndFlush(Order.builder()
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
        SellerOrder sellerOrder = sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(order)
            .store(store)
            .sellerOrderCode("SORD-" + UUID.randomUUID().toString().substring(0, 12))
            .subtotal(new BigDecimal("100000.00"))
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(new BigDecimal("100000.00"))
            .status(SellerOrderStatus.DELIVERED)
            .build());
        return orderItemRepository.saveAndFlush(OrderItem.builder()
            .sellerOrder(sellerOrder)
            .variant(variant)
            .productName(product.getName())
            .sku(variant.getSku())
            .unitPrice(variant.getPrice())
            .quantity(1)
            .subtotal(variant.getPrice())
            .build());
    }

    private MediaFile createMedia(User owner, MediaPurpose purpose, MediaType mediaType) {
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageKey("public/controller-test/" + UUID.randomUUID() + (mediaType == MediaType.IMAGE ? ".jpg" : ".mp4"))
            .originalFilename(mediaType == MediaType.IMAGE ? "img.jpg" : "vid.mp4")
            .mimeType(mediaType == MediaType.IMAGE ? "image/jpeg" : "video/mp4")
            .sizeBytes(1024L)
            .mediaType(mediaType)
            .purpose(purpose)
            .visibility(MediaVisibility.PUBLIC)
            .status(MediaStatus.PENDING_ATTACH)
            .snapshotProtected(false)
            .expiresAt(LocalDateTime.now().plusHours(1))
            .build());
    }

    @Test
    void guestCanQueryProductAndStoreReviewsAndSummaries_withFiltersPaginationAndNoSensitiveFields() throws Exception {
        User seller = createUser("seller");
        Store activeStore = createStore(seller, StoreStatus.ACTIVE);
        activeStore.setLogoUrl("https://cdn.smartshop.test/store-logo.png");
        activeStore = storeRepository.saveAndFlush(activeStore);
        Product product = createProduct(activeStore);

        User c1 = createUser("c1");
        User c2 = createUser("c2");
        User c3 = createUser("c3");

        OrderItem i1 = createDeliveredOrderItem(c1, activeStore, product);
        OrderItem i2 = createDeliveredOrderItem(c2, activeStore, product);
        OrderItem i3 = createDeliveredOrderItem(c3, activeStore, product);

        ProductReview prVisible1 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i1).product(product).user(c1).rating(5).comment("Awesome product")
            .status(ReviewStatus.VISIBLE).build());
        MediaFile img = createMedia(c1, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        mediaLinkService.attachMedia(c1.getId(), MediaEntityType.PRODUCT_REVIEW, prVisible1.getId(),
            List.of(new MediaAttachItem(img.getId(), 0)));
        reviewReplyService.createReply(seller.getId(), ReviewType.PRODUCT, prVisible1.getId(),
            ReviewReplyRequest.builder().replyText("Thank you!").build());

        ProductReview prVisible2 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i2).product(product).user(c2).rating(4).comment(null)
            .status(ReviewStatus.VISIBLE).build());

        productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i3).product(product).user(c3).rating(1).comment("Hidden product comment")
            .status(ReviewStatus.HIDDEN).build());

        StoreReview srVisible = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(i1.getSellerOrder()).store(activeStore).user(c1).rating(5).comment("Fast shipping")
            .status(ReviewStatus.VISIBLE).build());
        storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(i3.getSellerOrder()).store(activeStore).user(c3).rating(1).comment("Hidden store comment")
            .status(ReviewStatus.HIDDEN).build());

        // 1. Guest Product Review Listing (no auth header)
        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("size", "99"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.size").value(50))
            .andExpect(jsonPath("$.data.content", hasSize(2)))
            .andExpect(content().string(not(containsString("Hidden product comment"))))
            .andExpect(content().string(not(containsString(c1.getEmail()))))
            .andExpect(content().string(not(containsString("super-secret-hash"))));

        // Filter rating=5 & mediaFilter=IMAGE & hasComment=true
        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("rating", "5")
                .param("mediaFilter", "IMAGE")
                .param("hasComment", "true"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(prVisible1.getId()))
            .andExpect(jsonPath("$.data.content[0].authorUserId").value(c1.getId()))
            .andExpect(jsonPath("$.data.content[0].email").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].phone").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].tokenVersion").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].media", hasSize(1)))
            .andExpect(jsonPath("$.data.content[0].sellerReply.storeId").value(activeStore.getId()))
            .andExpect(jsonPath("$.data.content[0].sellerReply.storeLogoUrl").value("https://cdn.smartshop.test/store-logo.png"))
            .andExpect(jsonPath("$.data.content[0].sellerReply.replyText").value("Thank you!"));

        // Filter hasComment=false
        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("hasComment", "false"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(prVisible2.getId()))
            .andExpect(jsonPath("$.data.content[0].authorUserId").value(c2.getId()));

        // 2. Guest Product Review Summary
        mockMvc.perform(get("/api/v1/products/{productId}/reviews/summary", product.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalVisibleReviews").value(2))
            .andExpect(jsonPath("$.data.averageRating").value(4.5))
            .andExpect(jsonPath("$.data.withImageCount").value(1));

        // 3. Guest Store Review Listing
        mockMvc.perform(get("/api/v1/stores/{storeId}/reviews", activeStore.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].id").value(srVisible.getId()))
            .andExpect(jsonPath("$.data.content[0].authorUserId").value(c1.getId()))
            .andExpect(jsonPath("$.data.content[0].email").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].phone").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].passwordHash").doesNotExist())
            .andExpect(jsonPath("$.data.content[0].tokenVersion").doesNotExist())
            .andExpect(content().string(not(containsString("Hidden store comment"))));

        // 4. Guest Store Review Summary
        mockMvc.perform(get("/api/v1/stores/{storeId}/reviews/summary", activeStore.getId()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.totalVisibleReviews").value(1))
            .andExpect(jsonPath("$.data.averageRating").value(5.0));
    }

    @Test
    void returns404ForMissingProductOrInactiveStore_and400ForInvalidQueryParameters() throws Exception {
        User seller = createUser("seller");
        Store activeStore = createStore(seller, StoreStatus.ACTIVE);
        activeStore.setLogoUrl("https://cdn.smartshop.test/store-logo.png");
        activeStore = storeRepository.saveAndFlush(activeStore);
        Product product = createProduct(activeStore);

        User inactiveSeller = createUser("inactive-seller");
        Store suspendedStore = createStore(inactiveSeller, StoreStatus.SUSPENDED);

        // Missing product -> 404 PRODUCT_NOT_FOUND
        mockMvc.perform(get("/api/v1/products/{productId}/reviews", 99999999L))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/products/{productId}/reviews/summary", 99999999L))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_FOUND"));

        // Missing or non-ACTIVE store -> 404 STORE_NOT_FOUND
        mockMvc.perform(get("/api/v1/stores/{storeId}/reviews", 99999999L))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/stores/{storeId}/reviews", suspendedStore.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/stores/{storeId}/reviews/summary", suspendedStore.getId()))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("STORE_NOT_FOUND"));

        // Invalid query parameters -> 400
        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("rating", "6"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("INVALID_RATING_FILTER"));

        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("mediaFilter", "AUDIO"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("INVALID_MEDIA_FILTER"));

        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("sort", "oldest"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("INVALID_SORT"));

        mockMvc.perform(get("/api/v1/products/{productId}/reviews", product.getId())
                .param("rating", "not-a-number"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.errorCode").value("INVALID_REQUEST_PARAMETER"));
    }
}
