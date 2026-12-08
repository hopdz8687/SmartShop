package com.smartshop.modules.order.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.cart.entity.CartItem;
import com.smartshop.modules.cart.repository.CartItemRepository;
import com.smartshop.modules.catalog.entity.CategoryStatus;
import com.smartshop.modules.catalog.entity.Product;
import com.smartshop.modules.catalog.entity.ProductImage;
import com.smartshop.modules.catalog.entity.ProductStatus;
import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.catalog.entity.VariantStatus;
import com.smartshop.modules.catalog.repository.ProductImageRepository;
import com.smartshop.modules.catalog.repository.ProductVariantRepository;
import com.smartshop.modules.media.entity.MediaEntityType;
import com.smartshop.modules.media.entity.MediaFile;
import com.smartshop.modules.media.entity.MediaLink;
import com.smartshop.modules.media.entity.MediaPurpose;
import com.smartshop.modules.media.entity.MediaStatus;
import com.smartshop.modules.media.entity.MediaVisibility;
import com.smartshop.modules.media.repository.MediaFileRepository;
import com.smartshop.modules.media.repository.MediaLinkRepository;
import com.smartshop.modules.media.service.MediaReferenceSafetyService;
import com.smartshop.modules.media.storage.StorageProvider;
import com.smartshop.modules.order.dto.AppliedVoucherResponse;
import com.smartshop.modules.order.dto.CheckoutPreviewItemResponse;
import com.smartshop.modules.order.dto.CheckoutPreviewRequest;
import com.smartshop.modules.order.dto.CheckoutPreviewResponse;
import com.smartshop.modules.order.dto.CheckoutPreviewStoreResponse;
import com.smartshop.modules.order.dto.CheckoutRequest;
import com.smartshop.modules.order.dto.OrderItemResponse;
import com.smartshop.modules.order.dto.OrderResponse;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.dto.SellerOrderResponse;
import com.smartshop.modules.order.dto.StoreVoucherSelection;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.Payment;
import com.smartshop.modules.order.entity.PaymentMethod;
import com.smartshop.modules.order.entity.PaymentStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.entity.ShippingMethod;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.PaymentRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.store.entity.StoreStatus;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherUsage;
import com.smartshop.modules.voucher.entity.VoucherUsageStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
import com.smartshop.modules.voucher.repository.VoucherUsageRepository;
import com.smartshop.modules.voucher.service.VoucherService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

@Service
public class CheckoutService {

    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final OrderRepository orderRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final OrderItemRepository orderItemRepository;
    private final PaymentRepository paymentRepository;
    private final UserRepository userRepository;
    private final StoreRepository storeRepository;
    private final ShippingFeeService shippingFeeService;
    private final VoucherRepository voucherRepository;
    private final VoucherUsageRepository voucherUsageRepository;
    private final VoucherService voucherService;
    private final MediaLinkRepository mediaLinkRepository;
    private final MediaFileRepository mediaFileRepository;
    private final MediaReferenceSafetyService mediaReferenceSafetyService;
    private final StorageProvider storageProvider;

    public CheckoutService(
        CartItemRepository cartItemRepository,
        ProductVariantRepository variantRepository,
        ProductImageRepository imageRepository,
        OrderRepository orderRepository,
        SellerOrderRepository sellerOrderRepository,
        OrderItemRepository orderItemRepository,
        PaymentRepository paymentRepository,
        UserRepository userRepository,
        StoreRepository storeRepository,
        ShippingFeeService shippingFeeService,
        VoucherRepository voucherRepository,
        VoucherUsageRepository voucherUsageRepository,
        VoucherService voucherService,
        MediaLinkRepository mediaLinkRepository,
        MediaFileRepository mediaFileRepository,
        MediaReferenceSafetyService mediaReferenceSafetyService,
        StorageProvider storageProvider
    ) {
        this.cartItemRepository = cartItemRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.orderRepository = orderRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.orderItemRepository = orderItemRepository;
        this.paymentRepository = paymentRepository;
        this.userRepository = userRepository;
        this.storeRepository = storeRepository;
        this.shippingFeeService = shippingFeeService;
        this.voucherRepository = voucherRepository;
        this.voucherUsageRepository = voucherUsageRepository;
        this.voucherService = voucherService;
        this.mediaLinkRepository = mediaLinkRepository;
        this.mediaFileRepository = mediaFileRepository;
        this.mediaReferenceSafetyService = mediaReferenceSafetyService;
        this.storageProvider = storageProvider;
    }

    private record CheckoutLineSnapshot(
        Long cartItemId,
        Long storeId,
        String storeName,
        Long productId,
        Long variantId,
        String productName,
        String productImage,
        Long productImageMediaId,
        String variantDescription,
        String sku,
        BigDecimal unitPrice,
        int quantity,
        BigDecimal subtotal
    ) {
    }

    private record StoreOrderQuote(
        Long storeId,
        String storeName,
        BigDecimal subtotal,
        BigDecimal shippingFee,
        BigDecimal storeDiscountAmount,
        BigDecimal platformDiscountAmount,
        BigDecimal shippingDiscountAmount,
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        ShippingMethod shippingMethod,
        Voucher storeVoucher,
        AppliedVoucherResponse appliedStoreVoucher,
        List<CheckoutLineSnapshot> lines
    ) {
    }

    private record PreparedCheckout(
        List<Long> uniqueCartItemIds,
        List<CheckoutLineSnapshot> allLines,
        List<StoreOrderQuote> storeQuotes,
        BigDecimal orderSubtotal,
        BigDecimal orderShippingFee,
        BigDecimal orderDiscountAmount,
        BigDecimal orderTotalAmount,
        ShippingMethod shippingMethod,
        Voucher platformVoucher,
        BigDecimal platformDiscountAmount,
        AppliedVoucherResponse appliedPlatformVoucher,
        Voucher shippingVoucher,
        BigDecimal shippingDiscountAmount,
        AppliedVoucherResponse appliedShippingVoucher,
        List<AppliedVoucherResponse> appliedVouchers,
        LocalDateTime evaluatedAt
    ) {
    }

    @Transactional(readOnly = true)
    public CheckoutPreviewResponse previewCheckout(Long userId, CheckoutPreviewRequest request) {
        PreparedCheckout prepared = prepareCheckout(
            userId,
            request.getCartItemIds(),
            request.getShippingProvince(),
            ShippingMethod.STANDARD,
            request.getPlatformVoucherCode(),
            request.getShippingVoucherCode(),
            request.getStoreVouchers(),
            false
        );

        List<CheckoutPreviewStoreResponse> storeResponses = prepared.storeQuotes().stream()
            .map(quote -> CheckoutPreviewStoreResponse.builder()
                .storeId(quote.storeId())
                .storeName(quote.storeName())
                .subtotal(quote.subtotal())
                .shippingFee(quote.shippingFee())
                .discountAmount(quote.discountAmount())
                .storeDiscountAmount(quote.storeDiscountAmount())
                .platformDiscountAmount(quote.platformDiscountAmount())
                .shippingDiscountAmount(quote.shippingDiscountAmount())
                .totalAmount(quote.totalAmount())
                .shippingMethod(quote.shippingMethod())
                .appliedStoreVoucher(quote.appliedStoreVoucher())
                .items(quote.lines().stream()
                    .map(line -> CheckoutPreviewItemResponse.builder()
                        .cartItemId(line.cartItemId())
                        .variantId(line.variantId())
                        .productId(line.productId())
                        .productName(line.productName())
                        .productImage(line.productImage())
                        .variantDescription(line.variantDescription())
                        .sku(line.sku())
                        .unitPrice(line.unitPrice())
                        .quantity(line.quantity())
                        .subtotal(line.subtotal())
                        .build())
                    .toList())
                .build())
            .toList();

        return CheckoutPreviewResponse.builder()
            .subtotal(prepared.orderSubtotal())
            .shippingFee(prepared.orderShippingFee())
            .shippingDiscountAmount(prepared.shippingDiscountAmount())
            .discountAmount(prepared.orderDiscountAmount())
            .totalAmount(prepared.orderTotalAmount())
            .shippingMethod(prepared.shippingMethod())
            .totalItems(prepared.allLines().size())
            .storeCount(storeResponses.size())
            .appliedPlatformVoucher(prepared.appliedPlatformVoucher())
            .appliedShippingVoucher(prepared.appliedShippingVoucher())
            .stores(storeResponses)
            .build();
    }

    /**
     * Multi-vendor COD checkout within a single database transaction:
     * validates ownership, locks & validates vouchers in ascending voucherId order,
     * re-reads catalog state, computes server-side shipping fees & voucher discounts,
     * atomically decrements stock in ascending variantId order,
     * atomically increments voucher usage counts,
     * creates parent Order, per-Store SellerOrders, OrderItem snapshots, COD Payments,
     * VoucherUsages, and deletes only the selected CartItems.
     */
    @Transactional
    public OrderResponse checkout(Long userId, CheckoutRequest request) {
        PreparedCheckout prepared = prepareCheckout(
            userId,
            request.getCartItemIds(),
            request.getShippingProvince(),
            ShippingMethod.STANDARD,
            request.getPlatformVoucherCode(),
            request.getShippingVoucherCode(),
            request.getStoreVouchers(),
            true
        );

        // Atomic conditional stock decrement in ascending variantId order to reduce deadlock risk
        List<CheckoutLineSnapshot> sortedForStock = prepared.allLines().stream()
            .sorted(Comparator.comparing(CheckoutLineSnapshot::variantId))
            .toList();
        for (CheckoutLineSnapshot line : sortedForStock) {
            int updated = variantRepository.decrementStockIfAvailable(line.variantId(), line.quantity());
            if (updated == 0) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INSUFFICIENT_STOCK",
                    "Insufficient stock for SKU: " + line.sku()
                );
            }
        }

        // Atomic voucher usage increment in ascending voucherId order
        List<Voucher> vouchersToIncrement = collectVouchersAscending(prepared);
        for (Voucher voucher : vouchersToIncrement) {
            int updated = voucherRepository.incrementUsedCountIfAvailable(voucher.getId(), prepared.evaluatedAt());
            if (updated == 0) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "VOUCHER_USAGE_LIMIT_REACHED",
                    "Voucher usage limit has been reached: " + voucher.getCode()
                );
            }
        }

        User userRef = userRepository.getReferenceById(userId);
        Order order = Order.builder()
            .user(userRef)
            .orderCode(generateOrderCode("ORD"))
            .recipientName(request.getRecipientName().trim())
            .recipientPhone(request.getRecipientPhone().trim())
            .shippingProvince(request.getShippingProvince().trim())
            .shippingDistrict(trimToNull(request.getShippingDistrict()))
            .shippingWard(request.getShippingWard().trim())
            .shippingAddress(request.getShippingAddress().trim())
            .customerNote(trimToNull(request.getCustomerNote()))
            .subtotal(prepared.orderSubtotal())
            .shippingFee(prepared.orderShippingFee())
            .discountAmount(prepared.orderDiscountAmount())
            .totalAmount(prepared.orderTotalAmount())
            .orderStatus(OrderStatus.PENDING)
            .build();
        Order savedOrder = orderRepository.saveAndFlush(order);

        PaymentMethod effectivePaymentMethod = request.getPaymentMethod() != null
            ? request.getPaymentMethod()
            : PaymentMethod.COD;

        List<SellerOrderResponse> sellerOrderResponses = new ArrayList<>(prepared.storeQuotes().size());
        for (StoreOrderQuote quote : prepared.storeQuotes()) {
            SellerOrder sellerOrder = SellerOrder.builder()
                .order(savedOrder)
                .store(storeRepository.getReferenceById(quote.storeId()))
                .sellerOrderCode(generateOrderCode("SO"))
                .subtotal(quote.subtotal())
                .shippingFee(quote.shippingFee())
                .discountAmount(quote.discountAmount())
                .totalAmount(quote.totalAmount())
                .status(SellerOrderStatus.PENDING)
                .build();
            SellerOrder savedSellerOrder = sellerOrderRepository.saveAndFlush(sellerOrder);

            List<OrderItemResponse> itemResponses = new ArrayList<>(quote.lines().size());
            for (CheckoutLineSnapshot line : quote.lines()) {
                OrderItem orderItem = OrderItem.builder()
                    .sellerOrder(savedSellerOrder)
                    .variant(variantRepository.getReferenceById(line.variantId()))
                    .productName(line.productName())
                    .productImage(line.productImage())
                    .variantDescription(line.variantDescription())
                    .sku(line.sku())
                    .unitPrice(line.unitPrice())
                    .quantity(line.quantity())
                    .subtotal(line.subtotal())
                    .build();
                OrderItem savedItem = orderItemRepository.saveAndFlush(orderItem);
                itemResponses.add(OrderItemResponse.from(savedItem));
            }

            Payment payment = Payment.builder()
                .sellerOrder(savedSellerOrder)
                .paymentMethod(effectivePaymentMethod)
                .amount(savedSellerOrder.getTotalAmount())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
            Payment savedPayment = paymentRepository.saveAndFlush(payment);

            if (quote.storeVoucher() != null) {
                voucherUsageRepository.saveAndFlush(VoucherUsage.builder()
                    .voucher(quote.storeVoucher())
                    .user(userRef)
                    .order(savedOrder)
                    .sellerOrder(savedSellerOrder)
                    .voucherCode(quote.storeVoucher().getCode())
                    .discountAmount(quote.storeDiscountAmount())
                    .status(VoucherUsageStatus.APPLIED)
                    .build());
            }

            sellerOrderResponses.add(SellerOrderResponse.of(
                savedSellerOrder,
                itemResponses,
                PaymentResponse.from(savedPayment)
            ));
        }

        if (prepared.platformVoucher() != null) {
            voucherUsageRepository.saveAndFlush(VoucherUsage.builder()
                .voucher(prepared.platformVoucher())
                .user(userRef)
                .order(savedOrder)
                .sellerOrder(null)
                .voucherCode(prepared.platformVoucher().getCode())
                .discountAmount(prepared.platformDiscountAmount())
                .status(VoucherUsageStatus.APPLIED)
                .build());
        }

        if (prepared.shippingVoucher() != null) {
            voucherUsageRepository.saveAndFlush(VoucherUsage.builder()
                .voucher(prepared.shippingVoucher())
                .user(userRef)
                .order(savedOrder)
                .sellerOrder(null)
                .voucherCode(prepared.shippingVoucher().getCode())
                .discountAmount(prepared.shippingDiscountAmount())
                .status(VoucherUsageStatus.APPLIED)
                .build());
        }

        // Protect MediaFiles used as OrderItem.productImage snapshots within the same transaction
        protectOrderItemSnapshotMedia(prepared.allLines());

        // Delete only selected cart items after all order, stock & voucher updates succeed
        cartItemRepository.deleteByIdIn(prepared.uniqueCartItemIds());
        cartItemRepository.flush();

        return OrderResponse.of(savedOrder, sellerOrderResponses, prepared.appliedVouchers());
    }

    private void protectOrderItemSnapshotMedia(List<CheckoutLineSnapshot> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        Set<Long> mediaIdsToProtect = new LinkedHashSet<>();
        Set<String> storageKeysToLookup = new LinkedHashSet<>();

        for (CheckoutLineSnapshot line : lines) {
            if (line.productImageMediaId() != null) {
                mediaIdsToProtect.add(line.productImageMediaId());
            } else if (line.productImage() != null && !line.productImage().isBlank()) {
                String storageKey = mediaReferenceSafetyService.extractStorageKeyIfManagedPublicUrl(line.productImage());
                if (storageKey != null) {
                    storageKeysToLookup.add(storageKey);
                }
            }
        }

        if (!storageKeysToLookup.isEmpty()) {
            for (MediaFile mf : mediaFileRepository.findByStorageKeyIn(storageKeysToLookup)) {
                mediaIdsToProtect.add(mf.getId());
            }
        }

        if (mediaIdsToProtect.isEmpty()) {
            return;
        }

        List<Long> sortedMediaIds = mediaIdsToProtect.stream().sorted().toList();
        List<MediaFile> lockedMedia = mediaFileRepository.findAllByIdInForUpdateOrderByIdAsc(sortedMediaIds);
        boolean changed = false;
        for (MediaFile media : lockedMedia) {
            if (media.getStatus() != MediaStatus.DELETED && !Boolean.TRUE.equals(media.getSnapshotProtected())) {
                media.setSnapshotProtected(true);
                changed = true;
            }
        }
        if (changed) {
            mediaFileRepository.saveAllAndFlush(lockedMedia);
        }
    }

    private PreparedCheckout prepareCheckout(
        Long userId,
        List<Long> cartItemIds,
        String shippingProvince,
        ShippingMethod requestedMethod,
        String platformVoucherCode,
        String shippingVoucherCode,
        List<StoreVoucherSelection> storeVouchers,
        boolean lockVouchers
    ) {
        List<Long> uniqueIds = cartItemIds.stream().distinct().toList();
        List<CartItem> items = cartItemRepository.findWithDetailsByIdIn(uniqueIds);

        if (items.size() != uniqueIds.size()) {
            throw new ResourceNotFoundException("CART_ITEM_NOT_FOUND", "One or more selected cart items were not found");
        }

        for (CartItem item : items) {
            if (!item.getCart().getUser().getId().equals(userId)) {
                throw new BusinessException(
                    HttpStatus.FORBIDDEN,
                    "ACCESS_DENIED",
                    "You can only checkout items from your own cart"
                );
            }
        }

        List<Long> productIds = items.stream()
            .map(i -> i.getVariant().getProduct().getId())
            .distinct()
            .toList();
        Map<Long, String> primaryImages = new HashMap<>();
        Map<Long, Long> primaryMediaIds = new HashMap<>();
        if (!productIds.isEmpty()) {
            for (ProductImage img : imageRepository.findByProductIdInAndIsPrimaryTrue(productIds)) {
                primaryImages.putIfAbsent(img.getProduct().getId(), img.getImageUrl());
            }
            List<Long> missingIds = productIds.stream()
                .filter(id -> !primaryImages.containsKey(id))
                .toList();
            if (!missingIds.isEmpty()) {
                for (MediaLink link : mediaLinkRepository.findEntityMediaLinksByEntityIds(
                    MediaEntityType.PRODUCT,
                    missingIds,
                    MediaVisibility.PUBLIC,
                    MediaPurpose.PRODUCT_IMAGE,
                    MediaStatus.ATTACHED
                )) {
                    Long productId = link.getEntityId();
                    if (!primaryImages.containsKey(productId)) {
                        primaryImages.put(productId, storageProvider.buildPublicUrl(link.getMedia().getStorageKey()));
                        primaryMediaIds.put(productId, link.getMedia().getId());
                    }
                }
            }
        }

        List<CheckoutLineSnapshot> snapshots = new ArrayList<>(items.size());
        for (CartItem item : items) {
            ProductVariant variant = item.getVariant();
            Product product = variant.getProduct();

            if (variant.getStatus() != VariantStatus.ACTIVE
                || product.getDeletedAt() != null
                || product.getStatus() != ProductStatus.ACTIVE
                || product.getStore().getDeletedAt() != null
                || product.getStore().getStatus() != StoreStatus.ACTIVE
                || product.getStore().getUser() == null
                || product.getStore().getUser().getDeletedAt() != null
                || product.getStore().getUser().getStatus() != UserStatus.ACTIVE
                || product.getCategory().getStatus() != CategoryStatus.ACTIVE) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "PRODUCT_NOT_AVAILABLE",
                    "Product is no longer available: " + product.getName()
                );
            }

            if (variant.getStockQuantity() < item.getQuantity()) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "INSUFFICIENT_STOCK",
                    "Insufficient stock for SKU: " + variant.getSku()
                );
            }

            BigDecimal lineSubtotal = variant.getPrice()
                .multiply(BigDecimal.valueOf(item.getQuantity()))
                .setScale(2, RoundingMode.HALF_UP);
            snapshots.add(new CheckoutLineSnapshot(
                item.getId(),
                product.getStore().getId(),
                product.getStore().getStoreName(),
                product.getId(),
                variant.getId(),
                product.getName(),
                primaryImages.get(product.getId()),
                primaryMediaIds.get(product.getId()),
                variant.getVariantName(),
                variant.getSku(),
                variant.getPrice().setScale(2, RoundingMode.HALF_UP),
                item.getQuantity(),
                lineSubtotal
            ));
        }

        Map<Long, List<CheckoutLineSnapshot>> byStore = new LinkedHashMap<>();
        for (CheckoutLineSnapshot line : snapshots) {
            byStore.computeIfAbsent(line.storeId(), k -> new ArrayList<>()).add(line);
        }

        Map<Long, String> storeVoucherCodesByStoreId = parseAndValidateStoreVoucherSelections(
            storeVouchers,
            byStore
        );
        String normalizedPlatformCode = normalizeOptionalCode(platformVoucherCode);
        String normalizedShippingCode = normalizeOptionalCode(shippingVoucherCode);

        // Load requested vouchers (and lock with PESSIMISTIC_WRITE in ascending ID order during checkout)
        Map<String, Voucher> vouchersByCode = loadVouchersForCheckout(
            normalizedPlatformCode,
            normalizedShippingCode,
            storeVoucherCodesByStoreId,
            lockVouchers
        );

        LocalDateTime now = LocalDateTime.now();
        ShippingMethod effectiveMethod = shippingFeeService.resolveShippingMethod(requestedMethod);
        List<Long> orderedStoreIds = new ArrayList<>(byStore.keySet());
        Map<Long, BigDecimal> storeSubtotals = new LinkedHashMap<>();
        Map<Long, BigDecimal> storeShippingFees = new LinkedHashMap<>();
        Map<Long, Voucher> resolvedStoreVouchers = new LinkedHashMap<>();
        Map<Long, BigDecimal> storeDiscounts = new LinkedHashMap<>();
        Map<Long, BigDecimal> remainingAfterStore = new LinkedHashMap<>();

        BigDecimal orderSubtotal = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal totalRemainingAfterStore = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Long storeId : orderedStoreIds) {
            List<CheckoutLineSnapshot> storeLines = byStore.get(storeId);
            BigDecimal storeSubtotal = storeLines.stream()
                .map(CheckoutLineSnapshot::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
            BigDecimal storeShippingFee = shippingFeeService.calculateSellerOrderShippingFee(
                storeId,
                storeSubtotal,
                shippingProvince,
                effectiveMethod
            );

            storeSubtotals.put(storeId, storeSubtotal);
            storeShippingFees.put(storeId, storeShippingFee);
            orderSubtotal = orderSubtotal.add(storeSubtotal);

            BigDecimal storeDiscount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            String storeCode = storeVoucherCodesByStoreId.get(storeId);
            if (storeCode != null) {
                Voucher storeVoucher = vouchersByCode.get(storeCode);
                if (storeVoucher.getScopeType() != VoucherScopeType.STORE) {
                    throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "INVALID_VOUCHER_SCOPE",
                        "Only STORE vouchers can be applied to a store order: " + storeCode
                    );
                }
                long userAppliedCount = countUserAppliedUsages(storeVoucher.getId(), userId, lockVouchers);
                voucherService.validateVoucherEligibility(
                    storeVoucher,
                    storeId,
                    storeSubtotal,
                    userAppliedCount,
                    now
                );
                storeDiscount = voucherService.calculateDiscount(storeVoucher, storeSubtotal);
                resolvedStoreVouchers.put(storeId, storeVoucher);
            }

            BigDecimal remaining = storeSubtotal.subtract(storeDiscount).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
            storeDiscounts.put(storeId, storeDiscount);
            remainingAfterStore.put(storeId, remaining);
            totalRemainingAfterStore = totalRemainingAfterStore.add(remaining);
        }

        // Validate and calculate PLATFORM voucher
        Voucher platformVoucher = null;
        BigDecimal platformDiscountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (normalizedPlatformCode != null) {
            platformVoucher = vouchersByCode.get(normalizedPlatformCode);
            if (platformVoucher.getScopeType() != VoucherScopeType.PLATFORM) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VOUCHER_SCOPE",
                    "Only PLATFORM vouchers can be applied as platform voucher"
                );
            }
            long userAppliedCount = countUserAppliedUsages(platformVoucher.getId(), userId, lockVouchers);
            // Minimum order is checked on original order subtotal before STORE discounts
            voucherService.validateVoucherEligibility(
                platformVoucher,
                null,
                orderSubtotal,
                userAppliedCount,
                now
            );
            // Discount is calculated on remaining subtotal after STORE discounts
            platformDiscountAmount = voucherService.calculateDiscount(platformVoucher, totalRemainingAfterStore);
        }

        BigDecimal orderShippingFee = orderedStoreIds.stream()
            .map(storeShippingFees::get)
            .reduce(BigDecimal.ZERO, BigDecimal::add)
            .setScale(2, RoundingMode.HALF_UP);

        // Validate and calculate SHIPPING voucher on total original shipping fee
        Voucher shippingVoucher = null;
        BigDecimal shippingDiscountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (normalizedShippingCode != null) {
            shippingVoucher = vouchersByCode.get(normalizedShippingCode);
            if (shippingVoucher.getScopeType() != VoucherScopeType.SHIPPING) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VOUCHER_SCOPE",
                    "Only SHIPPING vouchers can be applied as shipping voucher"
                );
            }
            long userAppliedCount = countUserAppliedUsages(shippingVoucher.getId(), userId, lockVouchers);
            // Minimum order is checked on original goods subtotal before discounts
            voucherService.validateVoucherEligibility(
                shippingVoucher,
                null,
                orderSubtotal,
                userAppliedCount,
                now
            );
            shippingDiscountAmount = voucherService.calculateDiscount(shippingVoucher, orderShippingFee);
        }

        Map<Long, BigDecimal> platformAllocations = allocateProportionalDiscount(
            orderedStoreIds,
            remainingAfterStore,
            totalRemainingAfterStore,
            platformDiscountAmount
        );
        Map<Long, BigDecimal> shippingAllocations = allocateProportionalDiscount(
            orderedStoreIds,
            storeShippingFees,
            orderShippingFee,
            shippingDiscountAmount
        );

        List<StoreOrderQuote> storeQuotes = new ArrayList<>(orderedStoreIds.size());
        List<AppliedVoucherResponse> appliedVouchers = new ArrayList<>();
        BigDecimal orderDiscountAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal orderTotalAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        for (Long storeId : orderedStoreIds) {
            List<CheckoutLineSnapshot> storeLines = byStore.get(storeId);
            String storeName = storeLines.get(0).storeName();
            BigDecimal storeSubtotal = storeSubtotals.get(storeId);
            BigDecimal storeShippingFee = storeShippingFees.get(storeId);
            BigDecimal storeDiscount = storeDiscounts.get(storeId);
            BigDecimal platformAllocated = platformAllocations.getOrDefault(
                storeId,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            );
            BigDecimal shippingAllocated = shippingAllocations.getOrDefault(
                storeId,
                BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
            );
            BigDecimal totalStoreDiscount = storeDiscount
                .add(platformAllocated)
                .add(shippingAllocated)
                .setScale(2, RoundingMode.HALF_UP);
            BigDecimal storeTotal = storeSubtotal
                .add(storeShippingFee)
                .subtract(totalStoreDiscount)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

            Voucher storeVoucher = resolvedStoreVouchers.get(storeId);
            AppliedVoucherResponse appliedStoreVoucher = null;
            if (storeVoucher != null) {
                appliedStoreVoucher = AppliedVoucherResponse.builder()
                    .voucherCode(storeVoucher.getCode())
                    .voucherName(storeVoucher.getName())
                    .scopeType(storeVoucher.getScopeType())
                    .storeId(storeId)
                    .discountAmount(storeDiscount)
                    .build();
                appliedVouchers.add(appliedStoreVoucher);
            }

            storeQuotes.add(new StoreOrderQuote(
                storeId,
                storeName,
                storeSubtotal,
                storeShippingFee,
                storeDiscount,
                platformAllocated,
                shippingAllocated,
                totalStoreDiscount,
                storeTotal,
                effectiveMethod,
                storeVoucher,
                appliedStoreVoucher,
                storeLines
            ));

            orderDiscountAmount = orderDiscountAmount.add(totalStoreDiscount);
            orderTotalAmount = orderTotalAmount.add(storeTotal);
        }

        AppliedVoucherResponse appliedPlatformVoucher = null;
        if (platformVoucher != null) {
            appliedPlatformVoucher = AppliedVoucherResponse.builder()
                .voucherCode(platformVoucher.getCode())
                .voucherName(platformVoucher.getName())
                .scopeType(platformVoucher.getScopeType())
                .storeId(null)
                .discountAmount(platformDiscountAmount)
                .build();
            appliedVouchers.add(appliedPlatformVoucher);
        }

        AppliedVoucherResponse appliedShippingVoucher = null;
        if (shippingVoucher != null) {
            appliedShippingVoucher = AppliedVoucherResponse.builder()
                .voucherCode(shippingVoucher.getCode())
                .voucherName(shippingVoucher.getName())
                .scopeType(shippingVoucher.getScopeType())
                .storeId(null)
                .discountAmount(shippingDiscountAmount)
                .build();
            appliedVouchers.add(appliedShippingVoucher);
        }

        return new PreparedCheckout(
            uniqueIds,
            snapshots,
            storeQuotes,
            orderSubtotal,
            orderShippingFee,
            orderDiscountAmount,
            orderTotalAmount,
            effectiveMethod,
            platformVoucher,
            platformDiscountAmount,
            appliedPlatformVoucher,
            shippingVoucher,
            shippingDiscountAmount,
            appliedShippingVoucher,
            appliedVouchers,
            now
        );
    }

    private Map<Long, String> parseAndValidateStoreVoucherSelections(
        List<StoreVoucherSelection> storeVouchers,
        Map<Long, List<CheckoutLineSnapshot>> byStore
    ) {
        Map<Long, String> result = new LinkedHashMap<>();
        if (storeVouchers == null || storeVouchers.isEmpty()) {
            return result;
        }
        for (StoreVoucherSelection selection : storeVouchers) {
            if (selection == null || selection.getStoreId() == null) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_VOUCHER_SELECTION",
                    "Store voucher selection requires storeId"
                );
            }
            Long storeId = selection.getStoreId();
            if (!byStore.containsKey(storeId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "VOUCHER_STORE_MISMATCH",
                    "Selected store is not part of this checkout: " + storeId
                );
            }
            String normalizedCode = normalizeOptionalCode(selection.getVoucherCode());
            if (normalizedCode == null) {
                continue;
            }
            if (result.containsKey(storeId)) {
                throw new BusinessException(
                    HttpStatus.BAD_REQUEST,
                    "DUPLICATE_STORE_VOUCHER",
                    "Only one store voucher can be applied per store"
                );
            }
            result.put(storeId, normalizedCode);
        }
        return result;
    }

    private Map<String, Voucher> loadVouchersForCheckout(
        String platformCode,
        String shippingCode,
        Map<Long, String> storeVoucherCodes,
        boolean lockVouchers
    ) {
        Map<String, Voucher> byCode = new HashMap<>();
        TreeSet<Long> voucherIdsToLock = new TreeSet<>();

        if (platformCode != null) {
            Voucher v = voucherRepository.findWithStoreByCodeIgnoreCase(platformCode)
                .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found: " + platformCode));
            byCode.put(v.getCode(), v);
            voucherIdsToLock.add(v.getId());
        }

        if (shippingCode != null) {
            Voucher v = voucherRepository.findWithStoreByCodeIgnoreCase(shippingCode)
                .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found: " + shippingCode));
            byCode.put(v.getCode(), v);
            voucherIdsToLock.add(v.getId());
        }

        for (String code : storeVoucherCodes.values()) {
            Voucher v = voucherRepository.findWithStoreByCodeIgnoreCase(code)
                .orElseThrow(() -> new ResourceNotFoundException("VOUCHER_NOT_FOUND", "Voucher not found: " + code));
            byCode.put(v.getCode(), v);
            voucherIdsToLock.add(v.getId());
        }

        if (lockVouchers && !voucherIdsToLock.isEmpty()) {
            List<Voucher> locked = voucherRepository.findAllByIdInOrderByIdAscForUpdate(
                new ArrayList<>(voucherIdsToLock)
            );
            if (locked.size() != voucherIdsToLock.size()) {
                throw new ResourceNotFoundException("VOUCHER_NOT_FOUND", "One or more vouchers could not be loaded");
            }
            for (Voucher v : locked) {
                byCode.put(v.getCode(), v);
            }
        }

        return byCode;
    }

    private Map<Long, BigDecimal> allocateProportionalDiscount(
        List<Long> orderedStoreIds,
        Map<Long, BigDecimal> eligibleWeightsByStore,
        BigDecimal totalEligibleWeight,
        BigDecimal discountAmount
    ) {
        Map<Long, BigDecimal> allocations = new LinkedHashMap<>();
        for (Long storeId : orderedStoreIds) {
            allocations.put(storeId, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }
        if (discountAmount.compareTo(BigDecimal.ZERO) <= 0
            || totalEligibleWeight.compareTo(BigDecimal.ZERO) <= 0) {
            return allocations;
        }

        List<Long> eligibleStoreIds = orderedStoreIds.stream()
            .filter(id -> eligibleWeightsByStore.get(id).compareTo(BigDecimal.ZERO) > 0)
            .toList();
        if (eligibleStoreIds.isEmpty()) {
            return allocations;
        }

        BigDecimal allocatedSum = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (int i = 0; i < eligibleStoreIds.size() - 1; i++) {
            Long storeId = eligibleStoreIds.get(i);
            BigDecimal weight = eligibleWeightsByStore.get(storeId);
            BigDecimal share = discountAmount
                .multiply(weight)
                .divide(totalEligibleWeight, 2, RoundingMode.DOWN)
                .min(weight)
                .setScale(2, RoundingMode.HALF_UP);
            allocations.put(storeId, share);
            allocatedSum = allocatedSum.add(share);
        }

        Long lastStoreId = eligibleStoreIds.get(eligibleStoreIds.size() - 1);
        BigDecimal lastWeight = eligibleWeightsByStore.get(lastStoreId);
        BigDecimal remainder = discountAmount.subtract(allocatedSum).setScale(2, RoundingMode.HALF_UP);

        if (remainder.compareTo(lastWeight) <= 0) {
            allocations.put(lastStoreId, remainder.max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP));
        } else {
            allocations.put(lastStoreId, lastWeight);
            BigDecimal excess = remainder.subtract(lastWeight);
            for (int i = 0; i < eligibleStoreIds.size() - 1 && excess.compareTo(BigDecimal.ZERO) > 0; i++) {
                Long storeId = eligibleStoreIds.get(i);
                BigDecimal headRoom = eligibleWeightsByStore.get(storeId).subtract(allocations.get(storeId));
                if (headRoom.compareTo(BigDecimal.ZERO) > 0) {
                    BigDecimal extra = excess.min(headRoom);
                    allocations.put(storeId, allocations.get(storeId).add(extra));
                    excess = excess.subtract(extra);
                }
            }
        }

        return allocations;
    }

    private List<Voucher> collectVouchersAscending(PreparedCheckout prepared) {
        Map<Long, Voucher> uniqueById = new HashMap<>();
        for (StoreOrderQuote quote : prepared.storeQuotes()) {
            if (quote.storeVoucher() != null) {
                uniqueById.put(quote.storeVoucher().getId(), quote.storeVoucher());
            }
        }
        if (prepared.platformVoucher() != null) {
            uniqueById.put(prepared.platformVoucher().getId(), prepared.platformVoucher());
        }
        if (prepared.shippingVoucher() != null) {
            uniqueById.put(prepared.shippingVoucher().getId(), prepared.shippingVoucher());
        }
        return uniqueById.values().stream()
            .sorted(Comparator.comparing(Voucher::getId))
            .toList();
    }

    private long countUserAppliedUsages(Long voucherId, Long userId, boolean lockVouchers) {
        if (lockVouchers) {
            return voucherUsageRepository.findAppliedIdsForUpdate(voucherId, userId).size();
        }
        return voucherUsageRepository.countByVoucherIdAndUserIdAndStatus(
            voucherId,
            userId,
            VoucherUsageStatus.APPLIED
        );
    }

    private String normalizeOptionalCode(String code) {
        if (code == null) return null;
        String trimmed = code.trim();
        return trimmed.isEmpty() ? null : trimmed.toUpperCase(Locale.ROOT);
    }

    private String generateOrderCode(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
