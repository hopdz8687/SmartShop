package com.smartshop.modules.address;

import com.smartshop.modules.address.entity.Address;
import com.smartshop.modules.address.repository.AddressRepository;
import com.smartshop.modules.address.service.AddressService;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class AddressIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private AddressService addressService;

    @MockitoSpyBean
    private AddressRepository addressRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reset(addressRepository);
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createUser(String roleName, String fullName) {
        Role role = roleRepository.findByName(roleName).orElseThrow();
        User user = userRepository.saveAndFlush(User.builder()
            .email("addr-" + UUID.randomUUID() + "@test.com")
            .passwordHash(passwordEncoder.encode("Password123!"))
            .fullName(fullName)
            .phone("090" + String.valueOf(System.nanoTime()).substring(0, 7))
            .status(UserStatus.ACTIVE)
            .emailVerified(true)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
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
    @Transactional
    void customerShouldCrudSetDefaultAndPromoteOnDeleteDefault() throws Exception {
        User customer = createUser("CUSTOMER", "Address Owner");
        String token = tokenFor(customer, "CUSTOMER");

        // 1. Create first address even with isDefault=false -> auto true
        String create1 = mockMvc.perform(post("/api/v1/addresses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Nguyen Van A",
                      "phone": "0901234567",
                      "province": "Ho Chi Minh",
                      "ward": "Ben Nghe",
                      "addressDetail": "123 Le Loi",
                      "isDefault": false
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.isDefault").value(true))
            .andExpect(jsonPath("$.data.district").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        Long addr1Id = extractId(create1);

        // Unsetting default on current default address via PUT must be rejected (409)
        mockMvc.perform(put("/api/v1/addresses/" + addr1Id)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Nguyen Van A",
                      "phone": "0901234567",
                      "province": "Ho Chi Minh",
                      "ward": "Ben Nghe",
                      "addressDetail": "123 Le Loi",
                      "isDefault": false
                    }
                    """))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("DEFAULT_ADDRESS_REQUIRED"));

        assertThat(addressRepository.findById(addr1Id).orElseThrow().getIsDefault()).isTrue();

        // 2. Create second address as default -> clears addr1 default
        String create2 = mockMvc.perform(post("/api/v1/addresses")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Nguyen Van A",
                      "phone": "0909998887",
                      "province": "Ha Noi",
                      "district": "Cau Giay",
                      "ward": "Dich Vong",
                      "addressDetail": "45 Xuan Thuy",
                      "isDefault": true
                    }
                    """))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.isDefault").value(true))
            .andReturn().getResponse().getContentAsString();
        Long addr2Id = extractId(create2);

        // List returns default (addr2) first, then addr1
        mockMvc.perform(get("/api/v1/addresses")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(2))
            .andExpect(jsonPath("$.data[0].id").value(addr2Id))
            .andExpect(jsonPath("$.data[0].isDefault").value(true))
            .andExpect(jsonPath("$.data[1].id").value(addr1Id))
            .andExpect(jsonPath("$.data[1].isDefault").value(false));

        // 3. Switch default back to addr1 via PUT /default
        mockMvc.perform(put("/api/v1/addresses/" + addr1Id + "/default")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(addr1Id))
            .andExpect(jsonPath("$.data.isDefault").value(true));

        assertThat(addressRepository.findById(addr2Id).orElseThrow().getIsDefault()).isFalse();

        // 4. Update addr2 details
        mockMvc.perform(put("/api/v1/addresses/" + addr2Id)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Nguyen Van B",
                      "phone": "0912345678",
                      "province": "Da Nang",
                      "district": "Hai Chau",
                      "ward": "Thach Thang",
                      "addressDetail": "99 Bach Dang"
                    }
                    """))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.recipientName").value("Nguyen Van B"))
            .andExpect(jsonPath("$.data.province").value("Da Nang"))
            .andExpect(jsonPath("$.data.isDefault").value(false));

        // 5. Delete default address (addr1) -> addr2 is promoted to default
        mockMvc.perform(delete("/api/v1/addresses/" + addr1Id)
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/addresses")
                .header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(1))
            .andExpect(jsonPath("$.data[0].id").value(addr2Id))
            .andExpect(jsonPath("$.data[0].isDefault").value(true));
    }

    @Test
    @Transactional
    void shouldIsolateCustomerAddressesValidateInputAndReturnNotFound() throws Exception {
        User customer1 = createUser("CUSTOMER", "Customer One");
        User customer2 = createUser("CUSTOMER", "Customer Two");
        String token1 = tokenFor(customer1, "CUSTOMER");
        String token2 = tokenFor(customer2, "CUSTOMER");

        String createResp = mockMvc.perform(post("/api/v1/addresses")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Owner One",
                      "phone": "0901112223",
                      "province": "Ho Chi Minh",
                      "ward": "Phuong 1",
                      "addressDetail": "10 Nguyen Hue"
                    }
                    """))
            .andExpect(status().isCreated())
            .andReturn().getResponse().getContentAsString();
        Long addrId = extractId(createResp);

        // Customer 2 cannot see Customer 1's address in list
        mockMvc.perform(get("/api/v1/addresses")
                .header("Authorization", "Bearer " + token2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.length()").value(0));

        // Customer 2 cannot update, set-default, or delete Customer 1's address -> 403
        mockMvc.perform(put("/api/v1/addresses/" + addrId)
                .header("Authorization", "Bearer " + token2)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "Hacker",
                      "phone": "0900000000",
                      "province": "HCM",
                      "ward": "P1",
                      "addressDetail": "1 ABC"
                    }
                    """))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(put("/api/v1/addresses/" + addrId + "/default")
                .header("Authorization", "Bearer " + token2))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        mockMvc.perform(delete("/api/v1/addresses/" + addrId)
                .header("Authorization", "Bearer " + token2))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCESS_DENIED"));

        // Nonexistent ID -> 404
        mockMvc.perform(put("/api/v1/addresses/999999/default")
                .header("Authorization", "Bearer " + token1))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("ADDRESS_NOT_FOUND"));

        mockMvc.perform(delete("/api/v1/addresses/999999")
                .header("Authorization", "Bearer " + token1))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.errorCode").value("ADDRESS_NOT_FOUND"));

        // Invalid input -> 400
        mockMvc.perform(post("/api/v1/addresses")
                .header("Authorization", "Bearer " + token1)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "recipientName": "",
                      "phone": "",
                      "province": "",
                      "ward": "",
                      "addressDetail": ""
                    }
                    """))
            .andExpect(status().isBadRequest());
    }

    @Test
    @Transactional
    void shouldEnforceCustomerRoleOnly() throws Exception {
        User seller = createUser("SELLER", "Seller User");
        User admin = createUser("ADMIN", "Admin User");
        String sellerToken = tokenFor(seller, "SELLER");
        String adminToken = tokenFor(admin, "ADMIN");

        for (String roleToken : List.of(sellerToken, adminToken)) {
            mockMvc.perform(get("/api/v1/addresses")
                    .header("Authorization", "Bearer " + roleToken))
                .andExpect(status().isForbidden());

            mockMvc.perform(post("/api/v1/addresses")
                    .header("Authorization", "Bearer " + roleToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "recipientName": "Test",
                          "phone": "0901234567",
                          "province": "HCM",
                          "ward": "P1",
                          "addressDetail": "123 Street"
                        }
                        """))
                .andExpect(status().isForbidden());
        }

        // Unauthenticated -> 401
        mockMvc.perform(get("/api/v1/addresses"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldRollbackOldDefaultWhenSetDefaultFails() {
        User customer = createUser("CUSTOMER", "Rollback User");
        Address addr1 = addressRepository.saveAndFlush(Address.builder()
            .user(customer)
            .recipientName("Default One")
            .phone("0901111111")
            .province("HCM")
            .ward("P1")
            .addressDetail("1 Street")
            .isDefault(true)
            .build());
        Address addr2 = addressRepository.saveAndFlush(Address.builder()
            .user(customer)
            .recipientName("Second One")
            .phone("0902222222")
            .province("HCM")
            .ward("P2")
            .addressDetail("2 Street")
            .isDefault(false)
            .build());

        try {
            doThrow(new RuntimeException("Simulated DB failure on markAsDefault"))
                .when(addressRepository)
                .markAsDefault(eq(addr2.getId()), eq(customer.getId()), any());

            assertThatThrownBy(() -> addressService.setDefaultAddress(customer.getId(), addr2.getId()))
                .isInstanceOf(RuntimeException.class);

            reset(addressRepository);
            Address reloaded1 = addressRepository.findById(addr1.getId()).orElseThrow();
            Address reloaded2 = addressRepository.findById(addr2.getId()).orElseThrow();
            assertThat(reloaded1.getIsDefault()).isTrue();
            assertThat(reloaded2.getIsDefault()).isFalse();
        } finally {
            reset(addressRepository);
            addressRepository.deleteById(addr2.getId());
            addressRepository.deleteById(addr1.getId());
            userRoleRepository.deleteAll(userRoleRepository.findAll().stream()
                .filter(ur -> ur.getUser().getId().equals(customer.getId()))
                .toList());
            userRepository.deleteById(customer.getId());
        }
    }
}
