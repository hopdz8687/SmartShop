package com.smartshop.modules.shipment;

import com.smartshop.modules.order.entity.Order;
import com.smartshop.modules.order.entity.OrderStatus;
import com.smartshop.modules.order.entity.SellerOrder;
import com.smartshop.modules.order.entity.SellerOrderStatus;
import com.smartshop.modules.order.repository.OrderRepository;
import com.smartshop.modules.order.repository.SellerOrderRepository;
import com.smartshop.modules.shipment.entity.ShippingProvider;
import com.smartshop.modules.shipment.entity.ShippingProviderStatus;
import com.smartshop.modules.shipment.repository.ShipmentRepository;
import com.smartshop.modules.shipment.repository.ShippingProviderRepository;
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
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class ShipmentIntegrationTest {

    @Autowired
    private WebApplicationContext webApplicationContext;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private StoreRepository storeRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private SellerOrderRepository sellerOrderRepository;

    @Autowired
    private ShippingProviderRepository providerRepository;

    @Autowired
    private ShipmentRepository shipmentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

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

    private Order createParentOrder(User customer, OrderStatus status) {
        BigDecimal total = new BigDecimal("500000");
        return orderRepository.saveAndFlush(Order.builder()
            .user(customer)
            .orderCode("ORD-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .recipientName("Recipient")
            .recipientPhone("0909123456")
            .shippingProvince("HCM")
            .shippingWard("Ben Nghe")
            .shippingAddress("123 Le Loi")
            .subtotal(total)
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(total)
            .orderStatus(status)
            .build());
    }

    private SellerOrder createSellerOrder(Order parent, Store store, SellerOrderStatus status) {
        return sellerOrderRepository.saveAndFlush(SellerOrder.builder()
            .order(parent)
            .store(store)
            .sellerOrderCode("SO-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase())
            .subtotal(parent.getSubtotal())
            .shippingFee(BigDecimal.ZERO)
            .discountAmount(BigDecimal.ZERO)
            .totalAmount(parent.getTotalAmount())
            .status(status)
            .build());
    }

    private String tokenFor(User user, String... roles) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roles));
    }

    private Long extractId(String json) {
        int start = json.indexOf("\"id\":") + 5;
        int end = json.indexOf(",", start);
        return Long.parseLong(json.substring(start, end).trim());
    }

    @Test
    void shouldShipViewAndConfirmDeliveryWithParentStatusSync() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        User admin = createUser("ADMIN");
        Store store = createStore(seller, "Ship Store");
        ShippingProvider provider = providerRepository.saveAndFlush(ShippingProvider.builder()
            .name("Giao Hang Nhanh")
            .code("GHN-" + UUID.randomUUID().toString().substring(0, 6))
            .status(ShippingProviderStatus.ACTIVE)
            .build());

        Order parent = createParentOrder(customer, OrderStatus.PROCESSING);
        SellerOrder so = createSellerOrder(parent, store, SellerOrderStatus.PROCESSING);

        String sellerToken = tokenFor(seller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        // 1. Ship order
        String shipResp = mockMvc.perform(put("/api/v1/seller/orders/" + so.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "providerId": %d,
                      "trackingCode": "GHN123456789",
                      "note": "Fragile package"
                    }
                    """.formatted(provider.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.sellerOrderStatus").value("SHIPPED"))
            .andExpect(jsonPath("$.data.shipmentStatus").value("IN_TRANSIT"))
            .andExpect(jsonPath("$.data.trackingCode").value("GHN123456789"))
            .andExpect(jsonPath("$.data.providerCode").value(provider.getCode()))
            .andReturn().getResponse().getContentAsString();

        Long shipmentId = extractId(shipResp);
        assertThat(orderRepository.findById(parent.getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.SHIPPED);

        // 2. View shipment
        mockMvc.perform(get("/api/v1/seller/orders/" + so.getId() + "/shipment")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(shipmentId))
            .andExpect(jsonPath("$.data.trackingCode").value("GHN123456789"));

        // 3. Repeat ship must fail (409) and not create duplicate
        mockMvc.perform(put("/api/v1/seller/orders/" + so.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isConflict());

        // 4. Admin confirms delivery -> Shipment DELIVERED, SellerOrder DELIVERED, Order DELIVERED
        mockMvc.perform(put("/api/v1/admin/shipments/" + shipmentId + "/delivered")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.shipmentStatus").value("DELIVERED"))
            .andExpect(jsonPath("$.data.sellerOrderStatus").value("DELIVERED"));

        assertThat(orderRepository.findById(parent.getId()).orElseThrow().getOrderStatus())
            .isEqualTo(OrderStatus.DELIVERED);

        // 5. Repeat delivered must fail (409)
        mockMvc.perform(put("/api/v1/admin/shipments/" + shipmentId + "/delivered")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isConflict());
    }

    @Test
    void shouldRejectInvalidStatesCancelledOrdersAndRollbackOnInvalidProvider() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        Store store = createStore(seller, "Rollback Ship Store");
        String sellerToken = tokenFor(seller, "SELLER");

        SellerOrder cancelledSo = createSellerOrder(
            createParentOrder(customer, OrderStatus.CANCELLED), store, SellerOrderStatus.CANCELLED
        );
        SellerOrder pendingSo = createSellerOrder(
            createParentOrder(customer, OrderStatus.PENDING), store, SellerOrderStatus.PENDING
        );
        SellerOrder processingSo = createSellerOrder(
            createParentOrder(customer, OrderStatus.PROCESSING), store, SellerOrderStatus.PROCESSING
        );

        // Cancelled order cannot be shipped
        mockMvc.perform(put("/api/v1/seller/orders/" + cancelledSo.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ORDER_CANCELLED"));

        // PENDING order cannot be shipped
        mockMvc.perform(put("/api/v1/seller/orders/" + pendingSo.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("INVALID_ORDER_STATE"));

        // Invalid providerId must fail and NOT change SellerOrder status or create Shipment
        mockMvc.perform(put("/api/v1/seller/orders/" + processingSo.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"providerId": 999999}
                    """))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("PROVIDER_NOT_FOUND"));

        assertThat(sellerOrderRepository.findById(processingSo.getId()).orElseThrow().getStatus())
            .isEqualTo(SellerOrderStatus.PROCESSING);
        assertThat(shipmentRepository.existsBySellerOrderId(processingSo.getId())).isFalse();
    }

    @Test
    void shouldEnforceRoleAndStoreOwnershipForShipmentEndpoints() throws Exception {
        User customer = createUser("CUSTOMER");
        User admin = createUser("ADMIN");
        User seller1 = createUser("SELLER");
        Store store1 = createStore(seller1, "Store A");
        User seller2 = createUser("SELLER");
        createStore(seller2, "Store B");

        Order parent = createParentOrder(customer, OrderStatus.PROCESSING);
        SellerOrder so1 = createSellerOrder(parent, store1, SellerOrderStatus.PROCESSING);

        String seller1Token = tokenFor(seller1, "SELLER");
        String seller2Token = tokenFor(seller2, "SELLER");
        String custToken = tokenFor(customer, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        // Another seller cannot ship or view Store A's order
        mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/ship")
                .header("Authorization", "Bearer " + seller2Token))
            .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/seller/orders/" + so1.getId() + "/shipment")
                .header("Authorization", "Bearer " + seller2Token))
            .andExpect(status().isForbidden());

        // Customer / Admin cannot call Seller ship endpoint
        mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/ship")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/ship")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isForbidden());

        // Ship as Store A, then test non-Admin on /admin/shipments/{id}/delivered
        String shipResp = mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/ship")
                .header("Authorization", "Bearer " + seller1Token))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        Long shipmentId = extractId(shipResp);

        mockMvc.perform(put("/api/v1/admin/shipments/" + shipmentId + "/delivered")
                .header("Authorization", "Bearer " + seller1Token))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/shipments/" + shipmentId + "/delivered")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/admin/shipments/" + shipmentId + "/delivered"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void adminShouldListPendingDeliveryShipmentsWithSearchPaginationAndAuth() throws Exception {
        User customer = createUser("CUSTOMER");
        User seller = createUser("SELLER");
        User admin = createUser("ADMIN");
        Store store = createStore(seller, "Pending Ship Store");

        String sellerToken = tokenFor(seller, "SELLER");
        String custToken = tokenFor(customer, "CUSTOMER");
        String adminToken = tokenFor(admin, "ADMIN");

        SellerOrder so1 = createSellerOrder(
            createParentOrder(customer, OrderStatus.PROCESSING), store, SellerOrderStatus.PROCESSING
        );
        SellerOrder so2 = createSellerOrder(
            createParentOrder(customer, OrderStatus.PROCESSING), store, SellerOrderStatus.PROCESSING
        );
        SellerOrder so3 = createSellerOrder(
            createParentOrder(customer, OrderStatus.PROCESSING), store, SellerOrderStatus.PROCESSING
        );

        // Ship so1, so2, so3; then mark so1 as DELIVERED so only so2 & so3 remain pending delivery
        String ship1Resp = mockMvc.perform(put("/api/v1/seller/orders/" + so1.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingCode\":\"TRK-1\"}"))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsString();
        Long ship1Id = extractId(ship1Resp);

        mockMvc.perform(put("/api/v1/seller/orders/" + so2.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingCode\":\"TRK-2\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/seller/orders/" + so3.getId() + "/ship")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"trackingCode\":\"TRK-3\"}"))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/admin/shipments/" + ship1Id + "/delivered")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk());

        // Admin lists pending-delivery (newest first: so3 before so2, so1 excluded)
        mockMvc.perform(get("/api/v1/admin/shipments/pending-delivery")
                .header("Authorization", "Bearer " + adminToken)
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(2))
            .andExpect(jsonPath("$.data.content[0].sellerOrderCode").value(so3.getSellerOrderCode()))
            .andExpect(jsonPath("$.data.content[1].sellerOrderCode").value(so2.getSellerOrderCode()))
            .andExpect(jsonPath("$.data.content[0].storeName").value("Pending Ship Store"))
            .andExpect(jsonPath("$.data.content[0].trackingCode").value("TRK-3"));

        // Keyword search by sellerOrderCode
        mockMvc.perform(get("/api/v1/admin/shipments/pending-delivery")
                .header("Authorization", "Bearer " + adminToken)
                .param("keyword", so2.getSellerOrderCode()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1))
            .andExpect(jsonPath("$.data.content[0].sellerOrderCode").value(so2.getSellerOrderCode()));

        // Role enforcement
        mockMvc.perform(get("/api/v1/admin/shipments/pending-delivery")
                .header("Authorization", "Bearer " + custToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/shipments/pending-delivery")
                .header("Authorization", "Bearer " + sellerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/shipments/pending-delivery"))
            .andExpect(status().isUnauthorized());
    }
}
