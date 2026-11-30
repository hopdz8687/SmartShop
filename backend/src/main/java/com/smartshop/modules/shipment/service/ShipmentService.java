package com.smartshop.modules.shipment.service;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.common.exception.DuplicateResourceException;
import com.smartshop.common.exception.ResourceNotFoundException;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.order.service.OrderService;
import com.smartshop.modules.shipment.dto.AdminPendingShipmentResponse;
import com.smartshop.modules.shipment.dto.ShipOrderRequest;
import com.smartshop.modules.shipment.dto.ShipmentResponse;
import com.smartshop.modules.shipment.dto.ShippingProviderResponse;
import com.smartshop.modules.shipment.entity.Shipment;
import com.smartshop.modules.shipment.entity.ShipmentStatus;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.shipment.entity.ShippingProviderStatus;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.shipment.repository.ShippingProviderRepository;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.store.repository.StoreRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ShipmentService {

    private final ShipmentRepository shipmentRepository;
    private final ShippingProviderRepository providerRepository;
    private final SellerOrderRepository sellerOrderRepository;
    private final StoreRepository storeRepository;
    private final OrderService orderService;

    public ShipmentService(
        ShipmentRepository shipmentRepository,
        ShippingProviderRepository providerRepository,
        SellerOrderRepository sellerOrderRepository,
        StoreRepository storeRepository,
        OrderService orderService
    ) {
        this.shipmentRepository = shipmentRepository;
        this.providerRepository = providerRepository;
        this.sellerOrderRepository = sellerOrderRepository;
        this.storeRepository = storeRepository;
        this.orderService = orderService;
    }

    @Transactional
    public ShipmentResponse shipSellerOrder(
        Long sellerUserId,
        Long sellerOrderId,
        ShipOrderRequest request
    ) {
        Store store = resolveSellerStore(sellerUserId);
        SellerOrder sellerOrder = findOwnedSellerOrder(sellerOrderId, store.getId());

        if (sellerOrder.getStatus() == SellerOrderStatus.CANCELLED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_CANCELLED",
                "Cannot ship a cancelled order"
            );
        }
        if (sellerOrder.getStatus() != SellerOrderStatus.PROCESSING) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Order must be in PROCESSING status before shipping"
            );
        }
        if (shipmentRepository.existsBySellerOrderId(sellerOrderId)) {
            throw new DuplicateResourceException(
                "SHIPMENT_ALREADY_EXISTS",
                "Shipment already exists for this seller order"
            );
        }

        ShippingProvider provider = null;
        if (request != null && request.getProviderId() != null) {
            provider = providerRepository.findByIdAndStatus(
                    request.getProviderId(),
                    ShippingProviderStatus.ACTIVE
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                    "PROVIDER_NOT_FOUND",
                    "Active shipping provider not found"
                ));
        }

        orderService.markSellerOrderShipped(
            sellerOrderId,
            store.getId(),
            sellerOrder.getOrder().getId()
        );

        Shipment shipment = Shipment.builder()
            .sellerOrder(sellerOrderRepository.getReferenceById(sellerOrderId))
            .provider(provider)
            .trackingCode(request != null ? trimToNull(request.getTrackingCode()) : null)
            .shipmentStatus(ShipmentStatus.IN_TRANSIT)
            .shippedAt(LocalDateTime.now())
            .note(request != null ? trimToNull(request.getNote()) : null)
            .build();

        try {
            shipmentRepository.saveAndFlush(shipment);
        } catch (DataIntegrityViolationException ex) {
            throw new DuplicateResourceException(
                "SHIPMENT_ALREADY_EXISTS",
                "Shipment already exists for this seller order"
            );
        }

        Shipment reloaded = shipmentRepository.findWithDetailsBySellerOrderId(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SHIPMENT_NOT_FOUND", "Shipment not found"));
        return ShipmentResponse.from(reloaded);
    }

    @Transactional(readOnly = true)
    public ShipmentResponse getSellerOrderShipment(Long sellerUserId, Long sellerOrderId) {
        Store store = resolveSellerStore(sellerUserId);
        findOwnedSellerOrder(sellerOrderId, store.getId());

        Shipment shipment = shipmentRepository.findWithDetailsBySellerOrderId(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SHIPMENT_NOT_FOUND", "Shipment not found for this order"));
        return ShipmentResponse.from(shipment);
    }

    @Transactional
    public ShipmentResponse confirmShipmentDelivered(Long shipmentId) {
        Shipment shipment = shipmentRepository.findWithDetailsById(shipmentId)
            .orElseThrow(() -> new ResourceNotFoundException("SHIPMENT_NOT_FOUND", "Shipment not found"));

        SellerOrder sellerOrder = shipment.getSellerOrder();
        if (sellerOrder.getStatus() == SellerOrderStatus.CANCELLED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ORDER_CANCELLED",
                "Cannot confirm delivery for a cancelled order"
            );
        }
        if (sellerOrder.getStatus() != SellerOrderStatus.SHIPPED) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_ORDER_STATE",
                "Seller order must be in SHIPPED status before confirming delivery"
            );
        }

        int updated = shipmentRepository.markDeliveredIfInProgress(shipmentId, LocalDateTime.now());
        if (updated == 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "INVALID_SHIPMENT_STATE",
                "Shipment cannot be marked delivered from its current status"
            );
        }

        orderService.markSellerOrderDelivered(
            sellerOrder.getId(),
            sellerOrder.getStore().getId(),
            sellerOrder.getOrder().getId()
        );

        Shipment reloaded = shipmentRepository.findWithDetailsById(shipmentId)
            .orElseThrow(() -> new ResourceNotFoundException("SHIPMENT_NOT_FOUND", "Shipment not found"));
        return ShipmentResponse.from(reloaded);
    }

    @Transactional(readOnly = true)
    public List<ShippingProviderResponse> getActiveShippingProviders() {
        return providerRepository.findByStatusOrderByIdAsc(ShippingProviderStatus.ACTIVE)
            .stream()
            .map(ShippingProviderResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public Page<AdminPendingShipmentResponse> getPendingDeliveryShipments(String keyword, Pageable pageable) {
        Pageable effectivePageable = pageable.getSort().isUnsorted()
            ? PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by(Sort.Direction.DESC, "shippedAt", "id"))
            : pageable;
        return shipmentRepository.findPendingDelivery(trimToNull(keyword), effectivePageable)
            .map(AdminPendingShipmentResponse::from);
    }

    private Store resolveSellerStore(Long sellerUserId) {
        return storeRepository.findByUserId(sellerUserId)
            .filter(s -> s.getDeletedAt() == null)
            .orElseThrow(() -> new ResourceNotFoundException("STORE_NOT_FOUND", "Store not found for current seller"));
    }

    private SellerOrder findOwnedSellerOrder(Long sellerOrderId, Long storeId) {
        SellerOrder so = sellerOrderRepository.findWithOrderAndStoreById(sellerOrderId)
            .orElseThrow(() -> new ResourceNotFoundException("SELLER_ORDER_NOT_FOUND", "Seller order not found"));
        if (!so.getStore().getId().equals(storeId)) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCESS_DENIED",
                "You do not have permission to access this seller order"
            );
        }
        return so;
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
