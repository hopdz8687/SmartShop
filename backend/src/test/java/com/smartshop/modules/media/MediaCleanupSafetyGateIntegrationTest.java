package com.smartshop.modules.media;

import com.smartshop.modules.cart.entity.Cart;
import com.smartshop.modules.cart.entity.CartItem;
import com.smartshop.modules.cart.repository.CartItemRepository;
import com.smartshop.modules.cart.repository.CartRepository;
import com.smartshop.modules.catalog.entity.Category;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.CategoryRepository;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.config.MediaCleanupProperties;
import com.smartshop.modules.media.dto.MediaAttachItem;
import com.smartshop.modules.media.entity.MediaDeleteOutbox;
import com.smartshop.modules.media.entity.MediaDeleteOutboxStatus;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaType;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.entity.StorageProviderType;
import com.smartshop.modules.media.repository.MediaDeleteOutboxRepository;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaBucketReconciliationService;
import com.smartshop.modules.media.service.MediaDeleteOutboxService;
import com.smartshop.modules.media.service.MediaLinkService;
import com.smartshop.modules.media.service.MediaReferenceSafetyService;
import com.smartshop.modules.media.storage.StorageListPage;
import com.smartshop.modules.media.storage.StorageObjectSummary;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.dto.CheckoutRequest;
import com.smartshop.modules.order.dto.OrderResponse;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.service.CheckoutService;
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
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
    "app.media.r2.public-base-url=https://cdn.smartshop.test",
    "app.media.cleanup.delete-grace-minutes=60",
    "app.media.cleanup.reconcile-dry-run=false"
})
class MediaCleanupSafetyGateIntegrationTest {

    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final String PUBLIC_BASE = "https://cdn.smartshop.test";

    @Autowired
    private CheckoutService checkoutService;

    @Autowired
    private MediaLinkService mediaLinkService;

    @Autowired
    private MediaDeleteOutboxService outboxService;

    @Autowired
    private MediaBucketReconciliationService reconciliationService;

    @Autowired
    private MediaReferenceSafetyService referenceSafetyService;

    @Autowired
    private MediaCleanupProperties cleanupProperties;

    @Autowired
    private MediaFileRepository mediaFileRepository;

    @Autowired
    private MediaLinkRepository mediaLinkRepository;

    @Autowired
    private MediaDeleteOutboxRepository outboxRepository;

    @MockitoSpyBean
    private OrderItemRepository orderItemRepository;

    @Autowired
    private ProductImageRepository productImageRepository;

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
    private CartRepository cartRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private StorageProvider storageProvider;

    private User seller;
    private User buyer;
    private Store store;
    private Category category;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("DELETE FROM media_delete_outbox");
        jdbcTemplate.execute("DELETE FROM media_links");
        jdbcTemplate.execute("DELETE FROM media_files");

        when(storageProvider.buildPublicUrl(anyString()))
            .thenAnswer(inv -> PUBLIC_BASE + "/" + inv.getArgument(0, String.class));

        seller = createUser("seller-safety");
        buyer = createUser("buyer-safety");
        store = storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName("Safety Store " + UUID.randomUUID().toString().substring(0, 6))
            .slug("safety-store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
        category = categoryRepository.saveAndFlush(Category.builder()
            .name("Safety Cat " + UUID.randomUUID().toString().substring(0, 6))
            .slug("safety-cat-" + UUID.randomUUID().toString().substring(0, 8))
            .status(CategoryStatus.ACTIVE)
            .build());
    }

    @Test
    void checkoutProtectsOnlyUsedSnapshotMediaAndRetainsOnSellerDetach() {
        Product product = createProduct("Snapshot Camera");
        ProductVariant variant = createVariant(product, "SKU-SNAP-1", new BigDecimal("250000.00"), 10);

        MediaFile primaryMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_ATTACH);
        MediaFile secondaryMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_ATTACH);

        mediaLinkService.attachMedia(
            seller.getId(),
            MediaEntityType.PRODUCT,
            product.getId(),
            List.of(
                new MediaAttachItem(primaryMedia.getId(), 0),
                new MediaAttachItem(secondaryMedia.getId(), 1)
            )
        );

        CartItem cartItem = addCartItem(buyer, variant, 2);
        OrderResponse order = checkoutService.checkout(buyer.getId(), buildCheckoutRequest(cartItem.getId()));

        assertThat(order.getSellerOrders()).hasSize(1);
        assertThat(order.getSellerOrders().get(0).getItems().get(0).getProductImage())
            .isEqualTo(PUBLIC_BASE + "/" + primaryMedia.getStorageKey());

        MediaFile reloadedPrimary = mediaFileRepository.findById(primaryMedia.getId()).orElseThrow();
        MediaFile reloadedSecondary = mediaFileRepository.findById(secondaryMedia.getId()).orElseThrow();
        assertThat(reloadedPrimary.getSnapshotProtected()).isTrue();
        assertThat(reloadedSecondary.getSnapshotProtected()).isFalse();

        // Seller detaches primary image -> MUST transition to RETAINED with NO outbox and NO R2 delete
        mediaLinkService.detachMedia(seller.getId(), MediaEntityType.PRODUCT, product.getId(), List.of(primaryMedia.getId()));

        MediaFile afterDetach = mediaFileRepository.findById(primaryMedia.getId()).orElseThrow();
        assertThat(afterDetach.getStatus()).isEqualTo(MediaStatus.RETAINED);
        assertThat(outboxRepository.existsByMediaId(primaryMedia.getId())).isFalse();

        outboxService.processOutboxBatch(Clock.fixed(Instant.now().plusSeconds(7200), APP_ZONE), "worker-test");
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, primaryMedia.getStorageKey());
    }

    @Test
    void externalUrlsAreNeverIdentifiedAsManagedR2KeysAndNeverMarkedProtected() {
        assertThat(referenceSafetyService.extractStorageKeyIfManagedPublicUrl("https://external.cdn.com/photo.jpg"))
            .isNull();

        Product product = createProduct("External URL Product");
        ProductVariant variant = createVariant(product, "SKU-EXT-1", new BigDecimal("100000.00"), 5);
        productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl("https://external.cdn.com/photo.jpg")
            .displayOrder(0)
            .isPrimary(true)
            .build());

        MediaFile unattachedMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_ATTACH);
        CartItem cartItem = addCartItem(buyer, variant, 1);

        OrderResponse order = checkoutService.checkout(buyer.getId(), buildCheckoutRequest(cartItem.getId()));
        assertThat(order.getSellerOrders().get(0).getItems().get(0).getProductImage())
            .isEqualTo("https://external.cdn.com/photo.jpg");
        assertThat(mediaFileRepository.findById(unattachedMedia.getId()).orElseThrow().getSnapshotProtected())
            .isFalse();
    }

    @Test
    void preDeleteGateBlocksDeletionWhenMediaLinksOrLegacyUrlsOrOrderSnapshotExist() {
        Instant base = Instant.parse("2026-12-01T12:00:00Z");
        Clock runClock = Clock.fixed(base.plusSeconds(7200), APP_ZONE);
        LocalDateTime due = LocalDateTime.now(Clock.fixed(base, APP_ZONE));

        // 1. Media still referenced in media_links
        Product product = createProduct("Linked Product");
        MediaFile linkedMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.ATTACHED);
        mediaLinkRepository.saveAndFlush(MediaLink.builder()
            .media(linkedMedia)
            .entityType(MediaEntityType.PRODUCT)
            .entityId(product.getId())
            .displayOrder(0)
            .build());
        MediaDeleteOutbox linkedOutbox = saveOutbox(linkedMedia, due);

        // 2. Media referenced by legacy product_images.image_url
        MediaFile legacyProductMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_DELETE);
        productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl(PUBLIC_BASE + "/" + legacyProductMedia.getStorageKey())
            .displayOrder(1)
            .isPrimary(false)
            .build());
        MediaDeleteOutbox legacyOutbox = saveOutbox(legacyProductMedia, due);

        // 3. Media referenced by order_items.product_image even if snapshotProtected was false
        ProductVariant variant = createVariant(product, "SKU-GATE-1", new BigDecimal("50000.00"), 5);
        MediaFile orderSnapshotMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_DELETE);
        String snapshotUrl = PUBLIC_BASE + "/" + orderSnapshotMedia.getStorageKey();
        productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl(snapshotUrl)
            .displayOrder(0)
            .isPrimary(true)
            .build());
        CartItem cartItem = addCartItem(buyer, variant, 1);
        checkoutService.checkout(buyer.getId(), buildCheckoutRequest(cartItem.getId()));
        // Force snapshotProtected=false & PENDING_DELETE to simulate legacy pre-fix row
        jdbcTemplate.update(
            "UPDATE media_files SET snapshot_protected = 0, status = 'PENDING_DELETE' WHERE id = ?",
            orderSnapshotMedia.getId()
        );
        MediaDeleteOutbox orderSnapshotOutbox = saveOutbox(orderSnapshotMedia, due);

        outboxService.processOutboxBatch(runClock, "worker-gate");

        verify(storageProvider, never()).deleteObject(any(), eq(linkedMedia.getStorageKey()));
        verify(storageProvider, never()).deleteObject(any(), eq(legacyProductMedia.getStorageKey()));
        verify(storageProvider, never()).deleteObject(any(), eq(orderSnapshotMedia.getStorageKey()));

        assertThat(outboxRepository.findById(linkedOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.DONE);
        assertThat(outboxRepository.findById(legacyOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.FAILED);
        assertThat(outboxRepository.findById(orderSnapshotOutbox.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaDeleteOutboxStatus.DONE);
        assertThat(mediaFileRepository.findById(orderSnapshotMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.RETAINED);
    }

    @Test
    void preDeleteGateFailsClosedOnDatabaseLookupError() {
        Instant base = Instant.parse("2026-12-01T12:00:00Z");
        Clock runClock = Clock.fixed(base.plusSeconds(7200), APP_ZONE);

        MediaFile media = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_DELETE);
        MediaDeleteOutbox outbox = saveOutbox(media, LocalDateTime.now(Clock.fixed(base, APP_ZONE)));

        doThrow(new DataAccessResourceFailureException("Simulated order_items DB failure"))
            .when(orderItemRepository).existsByProductImageReference(any(), anyString());

        outboxService.processOutboxBatch(runClock, "worker-db-fail");

        verify(storageProvider, never()).deleteObject(any(), eq(media.getStorageKey()));
        MediaDeleteOutbox reloaded = outboxRepository.findById(outbox.getId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(reloaded.getClaimToken()).isNull();
    }

    @Test
    void gracePeriodPreventsPrematureDeleteAllowsReattachAndDeletesAfterExpiry() {
        Product product = createProduct("Grace Period Product");

        // Case A: Re-attach during grace period cancels deletion
        MediaFile reattachedMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_ATTACH);
        mediaLinkService.attachMedia(
            seller.getId(),
            MediaEntityType.PRODUCT,
            product.getId(),
            List.of(new MediaAttachItem(reattachedMedia.getId(), 0))
        );
        mediaLinkService.detachMedia(seller.getId(), MediaEntityType.PRODUCT, product.getId(), List.of(reattachedMedia.getId()));

        MediaDeleteOutbox pendingOutbox = outboxRepository.findByMediaId(reattachedMedia.getId()).orElseThrow();
        assertThat(pendingOutbox.getStatus()).isEqualTo(MediaDeleteOutboxStatus.PENDING);
        assertThat(pendingOutbox.getNextRetryAt()).isAfter(LocalDateTime.now(APP_ZONE).plusMinutes(30));

        // Re-attach while still within grace period
        mediaLinkService.attachMedia(
            seller.getId(),
            MediaEntityType.PRODUCT,
            product.getId(),
            List.of(new MediaAttachItem(reattachedMedia.getId(), 0))
        );
        assertThat(outboxRepository.findByMediaId(reattachedMedia.getId())).isEmpty();
        assertThat(mediaFileRepository.findById(reattachedMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.ATTACHED);

        // Even far in the future, re-attached media is never deleted
        outboxService.processOutboxBatch(Clock.fixed(Instant.now().plusSeconds(10_800), APP_ZONE), "worker-reattach");
        verify(storageProvider, never()).deleteObject(any(), eq(reattachedMedia.getStorageKey()));

        // Case B: Unreferenced media is NOT deleted before grace period expires, then IS deleted after expiry
        MediaFile expiredMedia = saveMedia(seller, MediaVisibility.PUBLIC, MediaPurpose.PRODUCT_IMAGE, MediaStatus.PENDING_ATTACH);
        mediaLinkService.attachMedia(
            seller.getId(),
            MediaEntityType.PRODUCT,
            product.getId(),
            List.of(new MediaAttachItem(expiredMedia.getId(), 1))
        );
        mediaLinkService.detachMedia(seller.getId(), MediaEntityType.PRODUCT, product.getId(), List.of(expiredMedia.getId()));

        // Before grace period (now + 10 min)
        int processedEarly = outboxService.processOutboxBatch(
            Clock.fixed(Instant.now().plusSeconds(600), APP_ZONE),
            "worker-early"
        );
        assertThat(processedEarly).isZero();
        verify(storageProvider, never()).deleteObject(any(), eq(expiredMedia.getStorageKey()));

        // After grace period (now + 65 min)
        int processedAfter = outboxService.processOutboxBatch(
            Clock.fixed(Instant.now().plusSeconds(3900), APP_ZONE),
            "worker-after"
        );
        assertThat(processedAfter).isEqualTo(1);
        verify(storageProvider, times(1)).deleteObject(MediaVisibility.PUBLIC, expiredMedia.getStorageKey());
        assertThat(mediaFileRepository.findById(expiredMedia.getId()).orElseThrow().getStatus())
            .isEqualTo(MediaStatus.DELETED);
    }

    @Test
    void reconciliationProtectsLegacyReferencedObjectsNotInMediaFilesAndSupportsDryRun() {
        Instant nowInstant = Instant.parse("2026-12-01T12:00:00Z");
        Clock fixedClock = Clock.fixed(nowInstant, APP_ZONE);
        Instant oldTime = Instant.parse("2026-11-30T10:00:00Z");

        String legacyKey = "public/product-image/legacy-only-" + UUID.randomUUID() + ".jpg";
        String trueOrphanKey = "public/product-image/true-orphan-" + UUID.randomUUID() + ".jpg";

        Product product = createProduct("Legacy Recon Product");
        productImageRepository.saveAndFlush(ProductImage.builder()
            .product(product)
            .imageUrl(PUBLIC_BASE + "/" + legacyKey)
            .displayOrder(0)
            .isPrimary(true)
            .build());

        when(storageProvider.listObjects(eq(MediaVisibility.PUBLIC), isNull(), anyInt()))
            .thenReturn(new StorageListPage(
                List.of(
                    new StorageObjectSummary(legacyKey, oldTime, 100L),
                    new StorageObjectSummary(trueOrphanKey, oldTime, 100L)
                ),
                null,
                false
            ));
        when(storageProvider.listObjects(eq(MediaVisibility.PRIVATE), isNull(), anyInt()))
            .thenReturn(new StorageListPage(List.of(), null, false));

        // 1. Dry-run enabled -> 0 deletions
        cleanupProperties.setReconcileDryRun(true);
        int dryRunDeleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(dryRunDeleted).isZero();
        verify(storageProvider, never()).deleteObject(any(), anyString());

        // 2. Dry-run disabled -> deletes ONLY trueOrphanKey, preserves legacyKey
        cleanupProperties.setReconcileDryRun(false);
        int actualDeleted = reconciliationService.reconcileAllBuckets(fixedClock);
        assertThat(actualDeleted).isEqualTo(1);
        verify(storageProvider, never()).deleteObject(MediaVisibility.PUBLIC, legacyKey);
        verify(storageProvider, times(1)).deleteObject(MediaVisibility.PUBLIC, trueOrphanKey);
    }

    private User createUser(String prefix) {
        return userRepository.saveAndFlush(User.builder()
            .email(prefix + "-" + UUID.randomUUID() + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvaluefortestonly0000000000000000000000000000")
            .fullName(prefix)
            .status(UserStatus.ACTIVE)
            .build());
    }

    private Product createProduct(String name) {
        return productRepository.saveAndFlush(Product.builder()
            .store(store)
            .category(category)
            .name(name)
            .slug("prod-" + UUID.randomUUID().toString().substring(0, 8))
            .status(ProductStatus.ACTIVE)
            .build());
    }

    private ProductVariant createVariant(Product product, String sku, BigDecimal price, int stock) {
        return variantRepository.saveAndFlush(ProductVariant.builder()
            .product(product)
            .variantName("Default")
            .sku(sku + "-" + UUID.randomUUID().toString().substring(0, 6))
            .price(price)
            .stockQuantity(stock)
            .status(VariantStatus.ACTIVE)
            .isDefault(true)
            .build());
    }

    private CartItem addCartItem(User user, ProductVariant variant, int quantity) {
        Cart cart = cartRepository.findByUserId(user.getId())
            .orElseGet(() -> cartRepository.saveAndFlush(Cart.builder().user(user).build()));
        return cartItemRepository.saveAndFlush(CartItem.builder()
            .cart(cart)
            .variant(variant)
            .quantity(quantity)
            .build());
    }

    private CheckoutRequest buildCheckoutRequest(Long cartItemId) {
        CheckoutRequest req = new CheckoutRequest();
        req.setCartItemIds(List.of(cartItemId));
        req.setRecipientName("Nguyen Van A");
        req.setRecipientPhone("0901234567");
        req.setShippingProvince("Ho Chi Minh");
        req.setShippingDistrict("District 1");
        req.setShippingWard("Ben Nghe");
        req.setShippingAddress("123 Le Loi");
        req.setPaymentMethod(PaymentMethod.COD);
        return req;
    }

    private MediaFile saveMedia(User owner, MediaVisibility visibility, MediaPurpose purpose, MediaStatus status) {
        String prefix = visibility == MediaVisibility.PUBLIC ? "public/" : "private/";
        return mediaFileRepository.saveAndFlush(MediaFile.builder()
            .owner(owner)
            .storageProvider(StorageProviderType.CLOUDFLARE_R2)
            .visibility(visibility)
            .purpose(purpose)
            .mediaType(MediaType.IMAGE)
            .storageKey(prefix + "product-image/" + UUID.randomUUID() + ".jpg")
            .originalFilename("photo.jpg")
            .mimeType("image/jpeg")
            .sizeBytes(2048L)
            .snapshotProtected(false)
            .status(status)
            .build());
    }

    private MediaDeleteOutbox saveOutbox(MediaFile media, LocalDateTime nextRetryAt) {
        return outboxRepository.saveAndFlush(MediaDeleteOutbox.builder()
            .media(media)
            .visibility(media.getVisibility())
            .storageKey(media.getStorageKey())
            .status(MediaDeleteOutboxStatus.PENDING)
            .retryCount(0)
            .nextRetryAt(nextRetryAt)
            .build());
    }
}
