package com.smartshop.modules.review;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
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
import com.smartshop.modules.review.dto.ProductReviewResponse;
import com.smartshop.modules.review.dto.ReviewReplyRequest;
import com.smartshop.modules.review.dto.ReviewSummaryResponse;
import com.smartshop.modules.review.dto.StoreReviewResponse;
import com.smartshop.modules.review.entity.ProductReview;
import com.smartshop.modules.review.entity.ReviewStatus;
import com.smartshop.modules.review.entity.ReviewType;
import com.smartshop.modules.review.entity.StoreReview;
import com.smartshop.modules.review.repository.ProductReviewRepository;
import com.smartshop.modules.review.repository.StoreReviewRepository;
import com.smartshop.modules.review.service.PublicReviewQueryService;
import com.smartshop.modules.review.service.ReviewReplyService;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class PublicReviewQueryServiceIntegrationTest {

    @Autowired private PublicReviewQueryService publicReviewQueryService;
    @Autowired private ReviewReplyService reviewReplyService;
    @Autowired private ProductReviewRepository productReviewRepository;
    @Autowired private StoreReviewRepository storeReviewRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private StoreRepository storeRepository;
    @Autowired private CategoryRepository categoryRepository;
    @Autowired private ProductRepository productRepository;
    @Autowired private ProductVariantRepository variantRepository;
    @Autowired private OrderRepository orderRepository;
    @Autowired private SellerOrderRepository sellerOrderRepository;
    @Autowired private OrderItemRepository orderItemRepository;
    @Autowired private MediaFileRepository mediaFileRepository;
    @Autowired private MediaLinkService mediaLinkService;
    @Autowired private EntityManagerFactory entityManagerFactory;

    @MockitoBean
    private StorageProvider storageProvider;

    @BeforeEach
    void setUp() {
        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> "https://cdn.smartshop.test/" + inv.getArgument(0));
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@test.com")
            .passwordHash("hash")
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
        Product product = productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(cat)
            .name("Prod " + UUID.randomUUID())
            .slug("prod-" + UUID.randomUUID())
            .status(ProductStatus.ACTIVE)
            .build());
        variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID())
            .variantName("Default")
            .price(new BigDecimal("100000.00"))
            .stockQuantity(10)
            .isDefault(true)
            .status(VariantStatus.ACTIVE)
            .build());
        return product;
    }

    private OrderItem createDeliveredOrderItem(User customer, Store store, Product product) {
        ProductVariant variant = variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .sku("SKU-" + UUID.randomUUID())
            .variantName("Default")
            .price(new BigDecimal("100000.00"))
            .stockQuantity(10)
            .isDefault(false)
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
            .storageKey("public/review-query/" + UUID.randomUUID() + (mediaType == MediaType.IMAGE ? ".jpg" : ".mp4"))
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
    void listing_filtersVisibilityAndResourceExistence_forProductAndStore() {
        User seller = createUser("seller");
        Store activeStore = createStore(seller, StoreStatus.ACTIVE);
        Product product = createProduct(activeStore);

        User inactiveSeller = createUser("inactive-seller");
        Store suspendedStore = createStore(inactiveSeller, StoreStatus.SUSPENDED);

        User c1 = createUser("c1");
        User c2 = createUser("c2");

        OrderItem item1 = createDeliveredOrderItem(c1, activeStore, product);
        OrderItem item2 = createDeliveredOrderItem(c2, activeStore, product);

        ProductReview visibleProd = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item1)
            .product(product)
            .user(c1)
            .rating(5)
            .comment("Visible product review")
            .status(ReviewStatus.VISIBLE)
            .build());
        productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(item2)
            .product(product)
            .user(c2)
            .rating(1)
            .comment("Hidden product review")
            .status(ReviewStatus.HIDDEN)
            .build());

        StoreReview visibleStore = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(item1.getSellerOrder())
            .store(activeStore)
            .user(c1)
            .rating(4)
            .comment("Visible store review")
            .status(ReviewStatus.VISIBLE)
            .build());
        storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(item2.getSellerOrder())
            .store(activeStore)
            .user(c2)
            .rating(2)
            .comment("Hidden store review")
            .status(ReviewStatus.HIDDEN)
            .build());

        Page<ProductReviewResponse> prodPage = publicReviewQueryService.getProductReviews(
            product.getId(), null, "ALL", null, "newest", 0, 10
        );
        assertThat(prodPage.getTotalElements()).isEqualTo(1);
        assertThat(prodPage.getContent()).extracting(ProductReviewResponse::getId).containsExactly(visibleProd.getId());

        Page<StoreReviewResponse> storePage = publicReviewQueryService.getStoreReviews(
            activeStore.getId(), null, "ALL", null, "newest", 0, 10
        );
        assertThat(storePage.getTotalElements()).isEqualTo(1);
        assertThat(storePage.getContent()).extracting(StoreReviewResponse::getId).containsExactly(visibleStore.getId());

        // Missing product -> 404 PRODUCT_NOT_FOUND
        assertThatThrownBy(() -> publicReviewQueryService.getProductReviews(99999999L, null, null, null, null, 0, 10))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "PRODUCT_NOT_FOUND");
        assertThatThrownBy(() -> publicReviewQueryService.getProductReviewSummary(99999999L))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "PRODUCT_NOT_FOUND");

        // Missing or non-ACTIVE store -> 404 STORE_NOT_FOUND
        assertThatThrownBy(() -> publicReviewQueryService.getStoreReviews(99999999L, null, null, null, null, 0, 10))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "STORE_NOT_FOUND");
        assertThatThrownBy(() -> publicReviewQueryService.getStoreReviews(suspendedStore.getId(), null, null, null, null, 0, 10))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "STORE_NOT_FOUND");
        assertThatThrownBy(() -> publicReviewQueryService.getStoreReviewSummary(suspendedStore.getId()))
            .isInstanceOf(ResourceNotFoundException.class)
            .hasFieldOrPropertyWithValue("errorCode", "STORE_NOT_FOUND");
    }

    @Test
    void filters_pagination_stableSort_andBatchLoadingAvoidNPlusOne() {
        User seller = createUser("seller");
        Store store = createStore(seller, StoreStatus.ACTIVE);
        Product product = createProduct(store);

        LocalDateTime sameTimestamp = LocalDateTime.of(2026, 12, 2, 12, 0, 0);

        User c1 = createUser("c1");
        User c2 = createUser("c2");
        User c3 = createUser("c3");
        User c4 = createUser("c4");

        // r1: rating 5, comment present, 2 images (tests totalElements not inflated by media)
        OrderItem i1 = createDeliveredOrderItem(c1, store, product);
        ProductReview r1 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i1).product(product).user(c1).rating(5).comment("Great quality").status(ReviewStatus.VISIBLE)
            .createdAt(sameTimestamp).build());
        MediaFile img1 = createMedia(c1, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile img2 = createMedia(c1, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        mediaLinkService.attachMedia(c1.getId(), MediaEntityType.PRODUCT_REVIEW, r1.getId(),
            List.of(new MediaAttachItem(img1.getId(), 0), new MediaAttachItem(img2.getId(), 1)));
        reviewReplyService.createReply(seller.getId(), ReviewType.PRODUCT, r1.getId(),
            ReviewReplyRequest.builder().replyText("Thanks c1!").build());

        // r2: rating 4, blank comment, 1 video
        OrderItem i2 = createDeliveredOrderItem(c2, store, product);
        ProductReview r2 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i2).product(product).user(c2).rating(4).comment("   ").status(ReviewStatus.VISIBLE)
            .createdAt(sameTimestamp).build());
        MediaFile vid1 = createMedia(c2, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);
        mediaLinkService.attachMedia(c2.getId(), MediaEntityType.PRODUCT_REVIEW, r2.getId(),
            List.of(new MediaAttachItem(vid1.getId(), 0)));

        // r3: rating 5, null comment, both image and video
        OrderItem i3 = createDeliveredOrderItem(c3, store, product);
        ProductReview r3 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i3).product(product).user(c3).rating(5).comment(null).status(ReviewStatus.VISIBLE)
            .createdAt(sameTimestamp).build());
        MediaFile img3 = createMedia(c3, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile vid2 = createMedia(c3, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);
        mediaLinkService.attachMedia(c3.getId(), MediaEntityType.PRODUCT_REVIEW, r3.getId(),
            List.of(new MediaAttachItem(img3.getId(), 0), new MediaAttachItem(vid2.getId(), 1)));

        // r4: rating 3, comment present, no media, no reply
        OrderItem i4 = createDeliveredOrderItem(c4, store, product);
        ProductReview r4 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i4).product(product).user(c4).rating(3).comment("Average").status(ReviewStatus.VISIBLE)
            .createdAt(sameTimestamp).build());

        // Rating filter
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), 5, "ALL", null, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r3.getId(), r1.getId());
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), 4, "ALL", null, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r2.getId());

        // Media filters
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "ALL", null, "newest", 0, 10)
            .getTotalElements()).isEqualTo(4);
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "IMAGE", null, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r3.getId(), r1.getId());
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "VIDEO", null, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r3.getId(), r2.getId());
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "IMAGE_AND_VIDEO", null, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r3.getId());

        // hasComment filters
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "ALL", true, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r4.getId(), r1.getId());
        assertThat(publicReviewQueryService.getProductReviews(product.getId(), null, "ALL", false, "newest", 0, 10)
            .getContent()).extracting(ProductReviewResponse::getId).containsExactly(r3.getId(), r2.getId());

        // Pagination & size > 50 cap & stable sort (created_at DESC, id DESC)
        Page<ProductReviewResponse> page0 = publicReviewQueryService.getProductReviews(
            product.getId(), null, "ALL", null, "newest", 0, 2
        );
        Page<ProductReviewResponse> page1 = publicReviewQueryService.getProductReviews(
            product.getId(), null, "ALL", null, "newest", 1, 2
        );
        assertThat(page0.getTotalElements()).isEqualTo(4);
        assertThat(page0.getContent()).extracting(ProductReviewResponse::getId).containsExactly(r4.getId(), r3.getId());
        assertThat(page1.getContent()).extracting(ProductReviewResponse::getId).containsExactly(r2.getId(), r1.getId());

        Page<ProductReviewResponse> capped = publicReviewQueryService.getProductReviews(
            product.getId(), null, "ALL", null, "newest", 0, 999
        );
        assertThat(capped.getSize()).isEqualTo(50);

        // Verify media & reply hydration
        ProductReviewResponse r1Dto = page1.getContent().stream()
            .filter(r -> r.getId().equals(r1.getId())).findFirst().orElseThrow();
        assertThat(r1Dto.getMedia()).hasSize(2);
        assertThat(r1Dto.getSellerReply()).isNotNull();
        assertThat(r1Dto.getSellerReply().getReplyText()).isEqualTo("Thanks c1!");

        ProductReviewResponse r4Dto = page0.getContent().stream()
            .filter(r -> r.getId().equals(r4.getId())).findFirst().orElseThrow();
        assertThat(r4Dto.getMedia()).isEmpty();
        assertThat(r4Dto.getSellerReply()).isNull();

        // Invalid filter inputs -> 400
        assertThatThrownBy(() -> publicReviewQueryService.getProductReviews(product.getId(), 6, "ALL", null, "newest", 0, 10))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> publicReviewQueryService.getProductReviews(product.getId(), null, "AUDIO", null, "newest", 0, 10))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThatThrownBy(() -> publicReviewQueryService.getProductReviews(product.getId(), null, "ALL", null, "oldest", 0, 10))
            .isInstanceOf(BusinessException.class)
            .extracting(ex -> ((BusinessException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);

        // N+1 check: query count for 4 reviews is bounded (product check + page + count + batch media + batch reply <= 5)
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        publicReviewQueryService.getProductReviews(product.getId(), null, "ALL", null, "newest", 0, 10);
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(5L);
    }

    @Test
    void summaryStatistics_computesVisibleOnly_halfUpAverage_allFiveRatingKeys_andIndependentProductStoreStats() {
        User seller = createUser("seller");
        Store store = createStore(seller, StoreStatus.ACTIVE);
        Product product = createProduct(store);
        Product emptyProduct = createProduct(store);

        // Empty product summary -> 0.0 and all 5 keys 0
        ReviewSummaryResponse emptySummary = publicReviewQueryService.getProductReviewSummary(emptyProduct.getId());
        assertThat(emptySummary.getTotalVisibleReviews()).isEqualTo(0L);
        assertThat(emptySummary.getAverageRating()).isEqualTo(0.0);
        assertThat(emptySummary.getRatingCounts()).containsEntry(1, 0L)
            .containsEntry(2, 0L).containsEntry(3, 0L).containsEntry(4, 0L).containsEntry(5, 0L);
        assertThat(emptySummary.getWithImageCount()).isEqualTo(0L);
        assertThat(emptySummary.getWithVideoCount()).isEqualTo(0L);
        assertThat(emptySummary.getWithImageAndVideoCount()).isEqualTo(0L);

        User c1 = createUser("c1");
        User c2 = createUser("c2");
        User c3 = createUser("c3");
        User c4 = createUser("c4");

        // Product visible: 5, 5, 4 -> sum 14 / 3 = 4.666... -> 4.7 HALF_UP; plus 1 HIDDEN (rating 1) ignored
        OrderItem i1 = createDeliveredOrderItem(c1, store, product);
        OrderItem i2 = createDeliveredOrderItem(c2, store, product);
        OrderItem i3 = createDeliveredOrderItem(c3, store, product);
        OrderItem i4 = createDeliveredOrderItem(c4, store, product);

        ProductReview pr1 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i1).product(product).user(c1).rating(5).status(ReviewStatus.VISIBLE).build());
        ProductReview pr2 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i2).product(product).user(c2).rating(5).status(ReviewStatus.VISIBLE).build());
        ProductReview pr3 = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i3).product(product).user(c3).rating(4).status(ReviewStatus.VISIBLE).build());
        ProductReview prHidden = productReviewRepository.saveAndFlush(ProductReview.builder()
            .orderItem(i4).product(product).user(c4).rating(1).status(ReviewStatus.HIDDEN).build());

        // Attach media: pr1 has image+video, pr2 has image only, prHidden has image (must be ignored!)
        MediaFile pImg1 = createMedia(c1, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile pVid1 = createMedia(c1, MediaPurpose.PRODUCT_REVIEW, MediaType.VIDEO);
        MediaFile pImg2 = createMedia(c2, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);
        MediaFile pImgHidden = createMedia(c4, MediaPurpose.PRODUCT_REVIEW, MediaType.IMAGE);

        mediaLinkService.attachMedia(c1.getId(), MediaEntityType.PRODUCT_REVIEW, pr1.getId(),
            List.of(new MediaAttachItem(pImg1.getId(), 0), new MediaAttachItem(pVid1.getId(), 1)));
        mediaLinkService.attachMedia(c2.getId(), MediaEntityType.PRODUCT_REVIEW, pr2.getId(),
            List.of(new MediaAttachItem(pImg2.getId(), 0)));
        mediaLinkService.attachMedia(c4.getId(), MediaEntityType.PRODUCT_REVIEW, prHidden.getId(),
            List.of(new MediaAttachItem(pImgHidden.getId(), 0)));

        // Store visible: 4, 3 -> average 3.5; independent from product
        StoreReview sr1 = storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(i1.getSellerOrder()).store(store).user(c1).rating(4).status(ReviewStatus.VISIBLE).build());
        storeReviewRepository.saveAndFlush(StoreReview.builder()
            .sellerOrder(i2.getSellerOrder()).store(store).user(c2).rating(3).status(ReviewStatus.VISIBLE).build());
        MediaFile sVid1 = createMedia(c1, MediaPurpose.STORE_REVIEW, MediaType.VIDEO);
        mediaLinkService.attachMedia(c1.getId(), MediaEntityType.STORE_REVIEW, sr1.getId(),
            List.of(new MediaAttachItem(sVid1.getId(), 0)));

        ReviewSummaryResponse productSummary = publicReviewQueryService.getProductReviewSummary(product.getId());
        assertThat(productSummary.getTotalVisibleReviews()).isEqualTo(3L);
        assertThat(productSummary.getAverageRating()).isEqualTo(4.7);
        assertThat(productSummary.getRatingCounts()).containsEntry(1, 0L)
            .containsEntry(2, 0L).containsEntry(3, 0L).containsEntry(4, 1L).containsEntry(5, 2L);
        assertThat(productSummary.getWithImageCount()).isEqualTo(2L);
        assertThat(productSummary.getWithVideoCount()).isEqualTo(1L);
        assertThat(productSummary.getWithImageAndVideoCount()).isEqualTo(1L);

        ReviewSummaryResponse storeSummary = publicReviewQueryService.getStoreReviewSummary(store.getId());
        assertThat(storeSummary.getTotalVisibleReviews()).isEqualTo(2L);
        assertThat(storeSummary.getAverageRating()).isEqualTo(3.5);
        assertThat(storeSummary.getRatingCounts()).containsEntry(3, 1L).containsEntry(4, 1L).containsEntry(5, 0L);
        assertThat(storeSummary.getWithImageCount()).isEqualTo(0L);
        assertThat(storeSummary.getWithVideoCount()).isEqualTo(1L);
        assertThat(storeSummary.getWithImageAndVideoCount()).isEqualTo(0L);
    }
}
