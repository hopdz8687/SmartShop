package com.smartshop.modules.voucher;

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
import com.smartshop.modules.voucher.entity.Voucher;
import com.smartshop.modules.voucher.entity.VoucherDiscountType;
import com.smartshop.modules.voucher.entity.VoucherScopeType;
import com.smartshop.modules.voucher.entity.VoucherStatus;
import com.smartshop.modules.voucher.repository.VoucherRepository;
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
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class VoucherManagementIntegrationTest {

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
    private VoucherRepository voucherRepository;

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
        User user = User.builder()
            .email(UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Pass@1234"))
            .fullName("Test " + roleName)
            .status(UserStatus.ACTIVE)
            .emailVerified(true)
            .build();
        User saved = userRepository.saveAndFlush(user);
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(saved.getId(), role.getId()))
            .user(saved)
            .role(role)
            .build());
        return saved;
    }

    private String tokenFor(User user, String roleName) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of(roleName));
    }

    private Store createStore(User seller, String name) {
        return storeRepository.saveAndFlush(Store.builder()
            .user(seller)
            .storeName(name)
            .slug("store-" + UUID.randomUUID().toString().substring(0, 8))
            .status(StoreStatus.ACTIVE)
            .build());
    }

    @Test
    void adminShouldCreateListUpdateAndTogglePlatformAndShippingVouchersButRejectStoreScope() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");
        LocalDateTime start = LocalDateTime.now().minusHours(1);
        LocalDateTime end = LocalDateTime.now().plusDays(7);

        // Create PLATFORM voucher (lowercase code normalized to uppercase)
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "plat50k",
                      "name": "Giam 50k toan san",
                      "scopeType": "PLATFORM",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 50000,
                      "minOrderAmount": 300000,
                      "usageLimit": 100,
                      "usageLimitPerUser": 1,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.code").value("PLAT50K"))
            .andExpect(jsonPath("$.data.scopeType").value("PLATFORM"))
            .andExpect(jsonPath("$.data.storeId").doesNotExist());

        // Create SHIPPING voucher (percentage with max cap)
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "ship50",
                      "name": "Giam 50%% phi ship",
                      "scopeType": "SHIPPING",
                      "discountType": "PERCENTAGE",
                      "discountValue": 50,
                      "maxDiscountAmount": 15000,
                      "minOrderAmount": 100000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.code").value("SHIP50"))
            .andExpect(jsonPath("$.data.scopeType").value("SHIPPING"))
            .andExpect(jsonPath("$.data.maxDiscountAmount").value(15000));

        // Admin cannot create STORE voucher
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "SHOPBAD",
                      "name": "Invalid scope",
                      "scopeType": "STORE",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 10000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_VOUCHER_SCOPE"));

        // Admin list & filter
        mockMvc.perform(get("/api/v1/admin/vouchers?scopeType=SHIPPING")
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].code").value("SHIP50"));

        Voucher plat = voucherRepository.findWithStoreByCodeIgnoreCase("PLAT50K").orElseThrow();
        mockMvc.perform(patch("/api/v1/admin/vouchers/" + plat.getId() + "/status")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    { "status": "INACTIVE" }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.status").value("INACTIVE"));
    }

    @Test
    void sellerShouldManageOwnStoreVouchersAndBeBlockedFromOthersAndNonStoreScopes() throws Exception {
        User seller1 = createUser("SELLER");
        Store store1 = createStore(seller1, "Store Alpha");
        String token1 = tokenFor(seller1, "SELLER");

        User seller2 = createUser("SELLER");
        createStore(seller2, "Store Beta");
        String token2 = tokenFor(seller2, "SELLER");

        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");

        LocalDateTime start = LocalDateTime.now().minusHours(1);
        LocalDateTime end = LocalDateTime.now().plusDays(5);

        // Seller1 creates STORE voucher
        mockMvc.perform(post("/api/v1/seller/vouchers")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "ALPHA10",
                      "name": "Giam 10%% Store Alpha",
                      "scopeType": "STORE",
                      "discountType": "PERCENTAGE",
                      "discountValue": 10,
                      "maxDiscountAmount": 30000,
                      "minOrderAmount": 150000,
                      "usageLimit": 20,
                      "usageLimitPerUser": 2,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.storeId").value(store1.getId()))
            .andExpect(jsonPath("$.data.scopeType").value("STORE"));

        // Seller1 cannot create PLATFORM or SHIPPING voucher
        mockMvc.perform(post("/api/v1/seller/vouchers")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "PLATBYSELLER",
                      "name": "Not allowed",
                      "scopeType": "PLATFORM",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 10000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_VOUCHER_SCOPE"));

        Voucher alpha = voucherRepository.findWithStoreByCodeIgnoreCase("ALPHA10").orElseThrow();

        // Seller2 cannot read or update Seller1's voucher
        mockMvc.perform(get("/api/v1/seller/vouchers/" + alpha.getId())
                .header("Authorization", "Bearer " + token2))
            .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/seller/vouchers/" + alpha.getId())
                .header("Authorization", "Bearer " + token2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "ALPHA10",
                      "name": "Hacked",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 1000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isForbidden());

        // Admin cannot manage Seller1's STORE voucher via Admin API
        mockMvc.perform(get("/api/v1/admin/vouchers/" + alpha.getId())
                .header("Authorization", "Bearer " + adminToken))
            .andExpect(status().isForbidden());

        // Seller1 updates own voucher
        mockMvc.perform(put("/api/v1/seller/vouchers/" + alpha.getId())
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "ALPHA10",
                      "name": "Giam 12%% Store Alpha",
                      "scopeType": "STORE",
                      "discountType": "PERCENTAGE",
                      "discountValue": 12,
                      "maxDiscountAmount": 40000,
                      "minOrderAmount": 100000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.discountValue").value(12));
    }

    @Test
    void shouldValidateDuplicateCodePercentageDatesAndRbac() throws Exception {
        User admin = createUser("ADMIN");
        String adminToken = tokenFor(admin, "ADMIN");
        User customer = createUser("CUSTOMER");
        String customerToken = tokenFor(customer, "CUSTOMER");
        LocalDateTime start = LocalDateTime.now().minusHours(1);
        LocalDateTime end = LocalDateTime.now().plusDays(2);

        // RBAC checks
        mockMvc.perform(get("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/seller/vouchers")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());

        // Percentage > 100 rejected
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "BADPCT",
                      "name": "Bad pct",
                      "scopeType": "PLATFORM",
                      "discountType": "PERCENTAGE",
                      "discountValue": 120,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_DISCOUNT_VALUE"));

        // End date before start date rejected
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "BADDATE",
                      "name": "Bad dates",
                      "scopeType": "PLATFORM",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 10000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(end, start)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_VOUCHER_DATES"));

        // Duplicate code rejected (case-insensitive)
        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "UNIQUE2026",
                      "name": "First",
                      "scopeType": "PLATFORM",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 10000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "code": "unique2026",
                      "name": "Duplicate",
                      "scopeType": "SHIPPING",
                      "discountType": "FIXED_AMOUNT",
                      "discountValue": 10000,
                      "startAt": "%s",
                      "endAt": "%s"
                    }
                    """.formatted(start, end)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("VOUCHER_CODE_EXISTS"));
    }

    @Test
    void customerPublicApiShouldReturnOnlyAvailableVouchersWithoutAdminFieldsAndAtomicCountersShouldWork() throws Exception {
        User admin = createUser("ADMIN");
        LocalDateTime now = LocalDateTime.now();

        Voucher active = voucherRepository.saveAndFlush(Voucher.builder()
            .code("PUBLIC30K")
            .name("Public 30k")
            .scopeType(VoucherScopeType.PLATFORM)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("30000"))
            .minOrderAmount(new BigDecimal("100000"))
            .usageLimit(1)
            .usedCount(0)
            .usageLimitPerUser(1)
            .startAt(now.minusHours(2))
            .endAt(now.plusDays(3))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        voucherRepository.saveAndFlush(Voucher.builder()
            .code("EXPIRED10K")
            .name("Expired")
            .scopeType(VoucherScopeType.PLATFORM)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("10000"))
            .minOrderAmount(BigDecimal.ZERO)
            .startAt(now.minusDays(5))
            .endAt(now.minusDays(1))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        // Public list includes PUBLIC30K and excludes EXPIRED10K
        mockMvc.perform(get("/api/v1/vouchers?scopeType=PLATFORM"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].code", hasItem("PUBLIC30K")))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem("EXPIRED10K"))));

        // Public lookup by code hides admin fields (usedCount, usageLimit, createdByUserId)
        mockMvc.perform(get("/api/v1/vouchers/public30k"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.code").value("PUBLIC30K"))
            .andExpect(jsonPath("$.data.usedCount").doesNotExist())
            .andExpect(jsonPath("$.data.usageLimit").doesNotExist())
            .andExpect(jsonPath("$.data.createdByUserId").doesNotExist());

        // Expired voucher cannot be retrieved via public code endpoint
        mockMvc.perform(get("/api/v1/vouchers/EXPIRED10K"))
            .andExpect(status().isNotFound());

        // Atomic counter: first increment succeeds, second fails when usageLimit=1
        assertThat(voucherRepository.incrementUsedCountIfAvailable(active.getId(), now)).isEqualTo(1);
        assertThat(voucherRepository.incrementUsedCountIfAvailable(active.getId(), now)).isEqualTo(0);
        assertThat(voucherRepository.decrementUsedCountIfPositive(active.getId(), now)).isEqualTo(1);
    }

    @Test
    void publicListingFiltersByScopeTypeStoreIdAndExcludesInvalidVouchers() throws Exception {
        User admin = createUser("ADMIN");
        User seller1 = createUser("SELLER");
        User seller2 = createUser("SELLER");
        User customer = createUser("CUSTOMER");

        Store store1 = createStore(seller1, "Public Voucher Store 1");
        Store store2 = createStore(seller2, "Public Voucher Store 2");
        LocalDateTime now = LocalDateTime.now();

        Voucher platActive = voucherRepository.saveAndFlush(Voucher.builder()
            .code("PLAT_LIST_OK_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Platform Active")
            .scopeType(VoucherScopeType.PLATFORM)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("25000"))
            .minOrderAmount(new BigDecimal("100000"))
            .usageLimit(10)
            .usedCount(0)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        Voucher shipActive = voucherRepository.saveAndFlush(Voucher.builder()
            .code("SHIP_LIST_OK_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Shipping Active")
            .scopeType(VoucherScopeType.SHIPPING)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("20000"))
            .minOrderAmount(new BigDecimal("50000"))
            .usageLimit(10)
            .usedCount(0)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        Voucher shipFuture = voucherRepository.saveAndFlush(Voucher.builder()
            .code("SHIP_FUTURE_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Shipping Not Started")
            .scopeType(VoucherScopeType.SHIPPING)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("20000"))
            .minOrderAmount(BigDecimal.ZERO)
            .startAt(now.plusHours(3))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        Voucher shipExhausted = voucherRepository.saveAndFlush(Voucher.builder()
            .code("SHIP_EXHAUSTED_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Shipping Exhausted")
            .scopeType(VoucherScopeType.SHIPPING)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("20000"))
            .minOrderAmount(BigDecimal.ZERO)
            .usageLimit(1)
            .usedCount(1)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        Voucher shipExpired = voucherRepository.saveAndFlush(Voucher.builder()
            .code("SHIP_EXPIRED_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Shipping Expired")
            .scopeType(VoucherScopeType.SHIPPING)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("20000"))
            .minOrderAmount(BigDecimal.ZERO)
            .startAt(now.minusDays(2))
            .endAt(now.minusMinutes(5))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(admin)
            .build());

        Voucher store1Voucher = voucherRepository.saveAndFlush(Voucher.builder()
            .code("STORE1_OK_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Store 1 Active")
            .scopeType(VoucherScopeType.STORE)
            .store(store1)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("15000"))
            .minOrderAmount(BigDecimal.ZERO)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(seller1)
            .build());

        Voucher store2Voucher = voucherRepository.saveAndFlush(Voucher.builder()
            .code("STORE2_OK_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase())
            .name("Store 2 Active")
            .scopeType(VoucherScopeType.STORE)
            .store(store2)
            .discountType(VoucherDiscountType.FIXED_AMOUNT)
            .discountValue(new BigDecimal("15000"))
            .minOrderAmount(BigDecimal.ZERO)
            .startAt(now.minusHours(1))
            .endAt(now.plusDays(2))
            .status(VoucherStatus.ACTIVE)
            .createdByUser(seller2)
            .build());

        // 1. Customer lists PLATFORM -> returns platActive, excludes SHIPPING & STORE
        mockMvc.perform(get("/api/v1/vouchers")
                .param("scopeType", "PLATFORM")
                .param("size", "50"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].code", hasItem(platActive.getCode())))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(shipActive.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(store1Voucher.getCode()))));

        // 2. Customer lists SHIPPING -> returns shipActive, excludes PLATFORM, STORE, future, exhausted, expired
        mockMvc.perform(get("/api/v1/vouchers")
                .param("scopeType", "SHIPPING")
                .param("size", "50"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].code", hasItem(shipActive.getCode())))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(platActive.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(store1Voucher.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(shipFuture.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(shipExhausted.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(shipExpired.getCode()))));

        // 3. Customer lists STORE with storeId -> returns only store1Voucher
        mockMvc.perform(get("/api/v1/vouchers")
                .param("scopeType", "STORE")
                .param("storeId", String.valueOf(store1.getId()))
                .param("size", "50"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[*].code", hasItem(store1Voucher.getCode())))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(store2Voucher.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(platActive.getCode()))))
            .andExpect(jsonPath("$.data.content[*].code", not(hasItem(shipActive.getCode()))));

        // 4. Security: unauthenticated / CUSTOMER cannot access admin voucher endpoint
        mockMvc.perform(get("/api/v1/admin/vouchers"))
            .andExpect(status().isUnauthorized());

        String customerToken = tokenFor(customer, "CUSTOMER");
        mockMvc.perform(get("/api/v1/admin/vouchers")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isForbidden());
    }
}
