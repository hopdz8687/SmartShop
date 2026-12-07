package com.smartshop.modules.returns;

import com.smartshop.modules.catalog.entity.ProductVariant;
import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderItem;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.repository.OrderItemRepository;
import com.smartshop.modules.returns.dto.ReturnRequestResponse;
import com.smartshop.modules.returns.entity.ReturnReasonType;
import com.smartshop.modules.returns.entity.ReturnRequest;
import com.smartshop.modules.returns.entity.ReturnRequestStatus;
import com.smartshop.modules.returns.repository.ReturnRequestRepository;
import com.smartshop.modules.returns.service.ReturnService;
import com.smartshop.modules.store.entity.Store;
import com.smartshop.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ReturnServiceTest {

    @Test
    void getMyReturnRequests_shouldBatchLoadOrderItemsWithoutNPlusOne() {
        User customer = User.builder().id(10L).fullName("Khách hàng").build();
        Store store1 = Store.builder().id(20L).storeName("Shop A").build();
        Store store2 = Store.builder().id(21L).storeName("Shop B").build();
        Order order = Order.builder().id(30L).orderCode("ORD-1").user(customer).build();

        SellerOrder so1 = SellerOrder.builder().id(101L).sellerOrderCode("SO-1").order(order).store(store1).build();
        SellerOrder so2 = SellerOrder.builder().id(102L).sellerOrderCode("SO-2").order(order).store(store2).build();

        ReturnRequest rr1 = ReturnRequest.builder()
            .id(1L)
            .returnCode("RET-1")
            .sellerOrder(so1)
            .customer(customer)
            .store(store1)
            .reasonType(ReturnReasonType.DEFECTIVE)
            .refundAmount(new BigDecimal("300000"))
            .status(ReturnRequestStatus.REQUESTED)
            .build();

        ReturnRequest rr2 = ReturnRequest.builder()
            .id(2L)
            .returnCode("RET-2")
            .sellerOrder(so2)
            .customer(customer)
            .store(store2)
            .reasonType(ReturnReasonType.WRONG_ITEM)
            .refundAmount(new BigDecimal("150000"))
            .status(ReturnRequestStatus.REFUNDED)
            .build();

        ProductVariant v1 = ProductVariant.builder().id(501L).build();
        ProductVariant v2 = ProductVariant.builder().id(502L).build();

        OrderItem oi1 = OrderItem.builder()
            .id(1001L)
            .sellerOrder(so1)
            .variant(v1)
            .productName("Sản phẩm 1")
            .productImage("https://cdn.example/1.jpg")
            .variantDescription("Đen - 128GB")
            .sku("SKU-1")
            .unitPrice(new BigDecimal("100000"))
            .quantity(2)
            .subtotal(new BigDecimal("200000"))
            .build();

        OrderItem oi2 = OrderItem.builder()
            .id(1002L)
            .sellerOrder(so1)
            .variant(v2)
            .productName("Sản phẩm 2")
            .productImage(null)
            .variantDescription("Trắng")
            .sku("SKU-2")
            .unitPrice(new BigDecimal("100000"))
            .quantity(1)
            .subtotal(new BigDecimal("100000"))
            .build();

        Pageable pageable = PageRequest.of(0, 10);
        AtomicInteger batchCallCount = new AtomicInteger(0);

        ReturnRequestRepository returnRepo = (ReturnRequestRepository) Proxy.newProxyInstance(
            ReturnRequestRepository.class.getClassLoader(),
            new Class<?>[]{ReturnRequestRepository.class},
            (proxy, method, args) -> {
                if ("findByCustomerIdOrderByCreatedAtDescIdDesc".equals(method.getName())) {
                    return new PageImpl<>(List.of(rr1, rr2), pageable, 2);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        OrderItemRepository orderItemRepo = (OrderItemRepository) Proxy.newProxyInstance(
            OrderItemRepository.class.getClassLoader(),
            new Class<?>[]{OrderItemRepository.class},
            (proxy, method, args) -> {
                if ("findBySellerOrderIdInOrderByIdAsc".equals(method.getName())) {
                    batchCallCount.incrementAndGet();
                    assertThat(args[0]).isEqualTo(List.of(101L, 102L));
                    return List.of(oi1, oi2);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        ReturnService returnService = new ReturnService(
            returnRepo, null, orderItemRepo, null, null, null, null, null, null, null
        );

        Page<ReturnRequestResponse> result = returnService.getMyReturnRequests(10L, pageable);

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent().get(0).getItems()).hasSize(2);
        assertThat(result.getContent().get(0).getItems().get(0).getProductName()).isEqualTo("Sản phẩm 1");
        assertThat(result.getContent().get(0).getItems().get(0).getProductImage()).isEqualTo("https://cdn.example/1.jpg");
        assertThat(result.getContent().get(0).getItems().get(0).getVariantDescription()).isEqualTo("Đen - 128GB");
        assertThat(result.getContent().get(0).getItems().get(0).getSku()).isEqualTo("SKU-1");
        assertThat(result.getContent().get(0).getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(result.getContent().get(0).getItems().get(1).getProductName()).isEqualTo("Sản phẩm 2");
        assertThat(result.getContent().get(1).getItems()).isEmpty();
        assertThat(batchCallCount.get()).isEqualTo(1);
    }

    @Test
    void getMyReturnRequests_shouldSkipBatchQueryWhenPageIsEmpty() {
        Pageable pageable = PageRequest.of(0, 10);
        AtomicInteger batchCallCount = new AtomicInteger(0);

        ReturnRequestRepository returnRepo = (ReturnRequestRepository) Proxy.newProxyInstance(
            ReturnRequestRepository.class.getClassLoader(),
            new Class<?>[]{ReturnRequestRepository.class},
            (proxy, method, args) -> {
                if ("findByCustomerIdOrderByCreatedAtDescIdDesc".equals(method.getName())) {
                    return Page.empty(pageable);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        OrderItemRepository orderItemRepo = (OrderItemRepository) Proxy.newProxyInstance(
            OrderItemRepository.class.getClassLoader(),
            new Class<?>[]{OrderItemRepository.class},
            (proxy, method, args) -> {
                batchCallCount.incrementAndGet();
                return List.of();
            }
        );

        ReturnService returnService = new ReturnService(
            returnRepo, null, orderItemRepo, null, null, null, null, null, null, null
        );

        Page<ReturnRequestResponse> result = returnService.getMyReturnRequests(10L, pageable);

        assertThat(result.getContent()).isEmpty();
        assertThat(batchCallCount.get()).isEqualTo(0);
    }

    @Test
    void getMyReturnRequestDetail_shouldReturnOrderItemSnapshots() {
        User customer = User.builder().id(10L).fullName("Khách hàng").build();
        Store store = Store.builder().id(20L).storeName("Shop A").build();
        Order order = Order.builder().id(30L).orderCode("ORD-1").user(customer).build();
        SellerOrder so = SellerOrder.builder().id(101L).sellerOrderCode("SO-1").order(order).store(store).build();

        ReturnRequest rr = ReturnRequest.builder()
            .id(1L)
            .returnCode("RET-1")
            .sellerOrder(so)
            .customer(customer)
            .store(store)
            .reasonType(ReturnReasonType.DEFECTIVE)
            .refundAmount(new BigDecimal("300000"))
            .status(ReturnRequestStatus.REQUESTED)
            .build();

        ProductVariant v1 = ProductVariant.builder().id(501L).build();
        ProductVariant v2 = ProductVariant.builder().id(502L).build();

        OrderItem oi1 = OrderItem.builder()
            .id(1001L)
            .sellerOrder(so)
            .variant(v1)
            .productName("Áo thun SmartShop")
            .productImage("https://cdn.example/ao.jpg")
            .variantDescription("Xanh - Size L")
            .sku("SKU-AO-L")
            .unitPrice(new BigDecimal("150000"))
            .quantity(2)
            .subtotal(new BigDecimal("300000"))
            .build();

        OrderItem oi2 = OrderItem.builder()
            .id(1002L)
            .sellerOrder(so)
            .variant(v2)
            .productName("Quần short")
            .productImage(null)
            .variantDescription("Đen - Size M")
            .sku("SKU-QUAN-M")
            .unitPrice(new BigDecimal("100000"))
            .quantity(1)
            .subtotal(new BigDecimal("100000"))
            .build();

        AtomicInteger queryCount = new AtomicInteger(0);

        ReturnRequestRepository returnRepo = (ReturnRequestRepository) Proxy.newProxyInstance(
            ReturnRequestRepository.class.getClassLoader(),
            new Class<?>[]{ReturnRequestRepository.class},
            (proxy, method, args) -> {
                if ("findWithDetailsById".equals(method.getName())) {
                    return Optional.of(rr);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        OrderItemRepository orderItemRepo = (OrderItemRepository) Proxy.newProxyInstance(
            OrderItemRepository.class.getClassLoader(),
            new Class<?>[]{OrderItemRepository.class},
            (proxy, method, args) -> {
                if ("findBySellerOrderIdInOrderByIdAsc".equals(method.getName())) {
                    queryCount.incrementAndGet();
                    assertThat(args[0]).isEqualTo(List.of(101L));
                    return List.of(oi1, oi2);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        ReturnService returnService = new ReturnService(
            returnRepo, null, orderItemRepo, null, null, null, null, null, null, null
        );

        ReturnRequestResponse result = returnService.getMyReturnRequestDetail(10L, 1L);

        assertThat(result.getReturnCode()).isEqualTo("RET-1");
        assertThat(result.getItems()).hasSize(2);
        assertThat(result.getItems().get(0).getId()).isEqualTo(1001L);
        assertThat(result.getItems().get(0).getProductName()).isEqualTo("Áo thun SmartShop");
        assertThat(result.getItems().get(0).getProductImage()).isEqualTo("https://cdn.example/ao.jpg");
        assertThat(result.getItems().get(0).getVariantDescription()).isEqualTo("Xanh - Size L");
        assertThat(result.getItems().get(0).getSku()).isEqualTo("SKU-AO-L");
        assertThat(result.getItems().get(0).getUnitPrice()).isEqualByComparingTo("150000");
        assertThat(result.getItems().get(0).getQuantity()).isEqualTo(2);
        assertThat(result.getItems().get(0).getSubtotal()).isEqualByComparingTo("300000");
        assertThat(result.getItems().get(1).getProductName()).isEqualTo("Quần short");
        assertThat(result.getItems().get(1).getProductImage()).isNull();
        assertThat(queryCount.get()).isEqualTo(1);
    }

    @Test
    void getMyReturnRequestDetail_shouldReturnEmptyItemsWhenNoOrderItemsFound() {
        User customer = User.builder().id(10L).fullName("Khách hàng").build();
        Store store = Store.builder().id(20L).storeName("Shop A").build();
        Order order = Order.builder().id(30L).orderCode("ORD-1").user(customer).build();
        SellerOrder so = SellerOrder.builder().id(101L).sellerOrderCode("SO-1").order(order).store(store).build();

        ReturnRequest rr = ReturnRequest.builder()
            .id(1L)
            .returnCode("RET-1")
            .sellerOrder(so)
            .customer(customer)
            .store(store)
            .reasonType(ReturnReasonType.DEFECTIVE)
            .refundAmount(new BigDecimal("300000"))
            .status(ReturnRequestStatus.REQUESTED)
            .build();

        ReturnRequestRepository returnRepo = (ReturnRequestRepository) Proxy.newProxyInstance(
            ReturnRequestRepository.class.getClassLoader(),
            new Class<?>[]{ReturnRequestRepository.class},
            (proxy, method, args) -> {
                if ("findWithDetailsById".equals(method.getName())) {
                    return Optional.of(rr);
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        OrderItemRepository orderItemRepo = (OrderItemRepository) Proxy.newProxyInstance(
            OrderItemRepository.class.getClassLoader(),
            new Class<?>[]{OrderItemRepository.class},
            (proxy, method, args) -> {
                if ("findBySellerOrderIdInOrderByIdAsc".equals(method.getName())) {
                    return List.of();
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );

        ReturnService returnService = new ReturnService(
            returnRepo, null, orderItemRepo, null, null, null, null, null, null, null
        );

        ReturnRequestResponse result = returnService.getMyReturnRequestDetail(10L, 1L);

        assertThat(result.getItems()).isEmpty();
    }
}
