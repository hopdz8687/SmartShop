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
import com.smartshop.modules.order.dto.CheckoutPreviewItemResponse;
import com.smartshop.modules.order.dto.CheckoutPreviewRequest;
import com.smartshop.modules.order.dto.CheckoutPreviewResponse;
import com.smartshop.modules.order.dto.CheckoutPreviewStoreResponse;
import com.smartshop.modules.order.dto.CheckoutRequest;
import com.smartshop.modules.order.dto.OrderItemResponse;
import com.smartshop.modules.order.dto.OrderResponse;
import com.smartshop.modules.order.dto.PaymentResponse;
import com.smartshop.modules.order.dto.SellerOrderResponse;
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
import com.smartshop.modules.store.repository.StoreRepository;
import com.smartshop.modules.user.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        ShippingFeeService shippingFeeService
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
    }

    private record CheckoutLineSnapshot(
        Long cartItemId,
        Long storeId,
        String storeName,
        Long productId,
        Long variantId,
        String productName,
        String productImage,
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
        BigDecimal discountAmount,
        BigDecimal totalAmount,
        ShippingMethod shippingMethod,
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
        ShippingMethod shippingMethod
    ) {
    }

    @Transactional(readOnly = true)
    public CheckoutPreviewResponse previewCheckout(Long userId, CheckoutPreviewRequest request) {
        PreparedCheckout prepared = prepareCheckout(
            userId,
            request.getCartItemIds(),
            request.getShippingProvince(),
            ShippingMethod.STANDARD
        );

        List<CheckoutPreviewStoreResponse> storeResponses = prepared.storeQuotes().stream()
            .map(quote -> CheckoutPreviewStoreResponse.builder()
                .storeId(quote.storeId())
                .storeName(quote.storeName())
                .subtotal(quote.subtotal())
                .shippingFee(quote.shippingFee())
                .discountAmount(quote.discountAmount())
                .totalAmount(quote.totalAmount())
                .shippingMethod(quote.shippingMethod())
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
            .discountAmount(prepared.orderDiscountAmount())
            .totalAmount(prepared.orderTotalAmount())
            .shippingMethod(prepared.shippingMethod())
            .totalItems(prepared.allLines().size())
            .storeCount(storeResponses.size())
            .stores(storeResponses)
            .build();
    }

    /**
     * Multi-vendor COD checkout within a single database transaction:
     * validates ownership, re-reads catalog state, computes server-side shipping fees,
     * atomically decrements stock in ascending variantId order,
     * creates parent Order, per-Store SellerOrders, OrderItem snapshots, COD Payments,
     * and deletes only the selected CartItems.
     */
    @Transactional
    public OrderResponse checkout(Long userId, CheckoutRequest request) {
        PreparedCheckout prepared = prepareCheckout(
            userId,
            request.getCartItemIds(),
            request.getShippingProvince(),
            ShippingMethod.STANDARD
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

        Order order = Order.builder()
            .user(userRepository.getReferenceById(userId))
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
                .paymentMethod(PaymentMethod.COD)
                .amount(savedSellerOrder.getTotalAmount())
                .paymentStatus(PaymentStatus.PENDING)
                .build();
            Payment savedPayment = paymentRepository.saveAndFlush(payment);

            sellerOrderResponses.add(SellerOrderResponse.of(
                savedSellerOrder,
                itemResponses,
                PaymentResponse.from(savedPayment)
            ));
        }

        // Delete only selected cart items after all order & stock updates succeed
        cartItemRepository.deleteByIdIn(prepared.uniqueCartItemIds());
        cartItemRepository.flush();

        return OrderResponse.of(savedOrder, sellerOrderResponses);
    }

    private PreparedCheckout prepareCheckout(
        Long userId,
        List<Long> cartItemIds,
        String shippingProvince,
        ShippingMethod requestedMethod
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
        if (!productIds.isEmpty()) {
            for (ProductImage img : imageRepository.findByProductIdInAndIsPrimaryTrue(productIds)) {
                primaryImages.putIfAbsent(img.getProduct().getId(), img.getImageUrl());
            }
        }

        List<CheckoutLineSnapshot> snapshots = new ArrayList<>(items.size());
        for (CartItem item : items) {
            ProductVariant variant = item.getVariant();
            Product product = variant.getProduct();

            if (variant.getStatus() != VariantStatus.ACTIVE
                || product.getDeletedAt() != null
                || product.getStatus() != ProductStatus.ACTIVE
                || product.getStore().getStatus() != StoreStatus.ACTIVE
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

            BigDecimal lineSubtotal = variant.getPrice().multiply(BigDecimal.valueOf(item.getQuantity()));
            snapshots.add(new CheckoutLineSnapshot(
                item.getId(),
                product.getStore().getId(),
                product.getStore().getStoreName(),
                product.getId(),
                variant.getId(),
                product.getName(),
                primaryImages.get(product.getId()),
                variant.getVariantName(),
                variant.getSku(),
                variant.getPrice(),
                item.getQuantity(),
                lineSubtotal
            ));
        }

        Map<Long, List<CheckoutLineSnapshot>> byStore = new LinkedHashMap<>();
        for (CheckoutLineSnapshot line : snapshots) {
            byStore.computeIfAbsent(line.storeId(), k -> new ArrayList<>()).add(line);
        }

        ShippingMethod effectiveMethod = shippingFeeService.resolveShippingMethod(requestedMethod);
        List<StoreOrderQuote> storeQuotes = new ArrayList<>(byStore.size());
        BigDecimal orderSubtotal = BigDecimal.ZERO;
        BigDecimal orderShippingFee = BigDecimal.ZERO;
        BigDecimal orderDiscountAmount = BigDecimal.ZERO;
        BigDecimal orderTotalAmount = BigDecimal.ZERO;

        for (Map.Entry<Long, List<CheckoutLineSnapshot>> entry : byStore.entrySet()) {
            Long storeId = entry.getKey();
            List<CheckoutLineSnapshot> storeLines = entry.getValue();
            String storeName = storeLines.get(0).storeName();

            BigDecimal storeSubtotal = storeLines.stream()
                .map(CheckoutLineSnapshot::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

            BigDecimal storeShippingFee = shippingFeeService.calculateSellerOrderShippingFee(
                storeId,
                storeSubtotal,
                shippingProvince,
                effectiveMethod
            );
            BigDecimal storeDiscount = BigDecimal.ZERO;
            BigDecimal storeTotal = storeSubtotal.add(storeShippingFee).subtract(storeDiscount);

            storeQuotes.add(new StoreOrderQuote(
                storeId,
                storeName,
                storeSubtotal,
                storeShippingFee,
                storeDiscount,
                storeTotal,
                effectiveMethod,
                storeLines
            ));

            orderSubtotal = orderSubtotal.add(storeSubtotal);
            orderShippingFee = orderShippingFee.add(storeShippingFee);
            orderDiscountAmount = orderDiscountAmount.add(storeDiscount);
            orderTotalAmount = orderTotalAmount.add(storeTotal);
        }

        return new PreparedCheckout(
            uniqueIds,
            snapshots,
            storeQuotes,
            orderSubtotal,
            orderShippingFee,
            orderDiscountAmount,
            orderTotalAmount,
            effectiveMethod
        );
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
