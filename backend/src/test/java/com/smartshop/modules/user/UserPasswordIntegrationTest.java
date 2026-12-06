package com.smartshop.modules.user;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class UserPasswordIntegrationTest {

    private static final String INITIAL_PASSWORD = "OldPassword123";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    private User customer;
    private User seller;
    private User admin;
    private String customerToken;
    private String sellerToken;
    private String adminToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();

        String suffix = UUID.randomUUID().toString().substring(0, 8);
        customer = createUserWithRole("pwd-cust-" + suffix + "@smartshop.local", "Customer Pwd", "CUSTOMER");
        seller = createUserWithRole("pwd-sell-" + suffix + "@smartshop.local", "Seller Pwd", "SELLER");
        admin = createUserWithRole("pwd-adm-" + suffix + "@smartshop.local", "Admin Pwd", "ADMIN");

        customerToken = jwtService.generateToken(customer.getId(), customer.getEmail(), List.of("CUSTOMER"));
        sellerToken = jwtService.generateToken(seller.getId(), seller.getEmail(), List.of("SELLER"));
        adminToken = jwtService.generateToken(admin.getId(), admin.getEmail(), List.of("ADMIN"));
    }

    @Test
    void customerSellerAndAdminCanChangePasswordAndLoginWithNewPassword() throws Exception {
        String newCustomerPassword = "NewCustomerPass99";

        MvcResult changeRes = mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", newCustomerPassword,
                    "confirmPassword", newCustomerPassword
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andReturn();

        String body = changeRes.getResponse().getContentAsString();
        assertThat(body).doesNotContain(INITIAL_PASSWORD);
        assertThat(body).doesNotContain(newCustomerPassword);
        assertThat(body).doesNotContain("passwordHash");

        // Old JWT is immediately invalidated due to tokenVersion increment
        assertThat(userRepository.findById(customer.getId()).orElseThrow().getTokenVersion()).isEqualTo(1);
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + customerToken))
            .andExpect(status().isUnauthorized());

        // Old password rejected, new password accepted for login
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", customer.getEmail(),
                    "password", INITIAL_PASSWORD
                ))))
            .andExpect(status().isUnauthorized());

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "email", customer.getEmail(),
                    "password", newCustomerPassword
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.accessToken").isNotEmpty())
            .andReturn();

        String newCustomerToken = objectMapper.readTree(loginRes.getResponse().getContentAsString())
            .path("data").path("accessToken").asText();

        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + newCustomerToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.id").value(customer.getId()));

        // Seller & Admin can change their own passwords
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + sellerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "NewSellerPass99",
                    "confirmPassword", "NewSellerPass99"
                ))))
            .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "NewAdminPass99",
                    "confirmPassword", "NewAdminPass99"
                ))))
            .andExpect(status().isOk());
    }

    @Test
    void rejectsGuestWrongCurrentPasswordInvalidLengthMismatchAndUnchangedPassword() throws Exception {
        // Guest blocked
        mockMvc.perform(put("/api/v1/users/me/password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "ValidNewPass123",
                    "confirmPassword", "ValidNewPass123"
                ))))
            .andExpect(status().isUnauthorized());

        // Wrong current password -> 400 INVALID_CURRENT_PASSWORD
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", "WrongPassword123",
                    "newPassword", "ValidNewPass123",
                    "confirmPassword", "ValidNewPass123"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("INVALID_CURRENT_PASSWORD"));

        // Empty, < 8 chars, > 72 chars -> 400 VALIDATION_ERROR
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "   ",
                    "confirmPassword", "   "
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "short77",
                    "confirmPassword", "short77"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        String tooLong = "a".repeat(73);
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", tooLong,
                    "confirmPassword", tooLong
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // Confirmation mismatch
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", "ValidNewPass123",
                    "confirmPassword", "DifferentPass123"
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PASSWORD_CONFIRMATION_MISMATCH"));

        // Unchanged password -> 400 PASSWORD_UNCHANGED
        mockMvc.perform(put("/api/v1/users/me/password")
                .header("Authorization", "Bearer " + customerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "currentPassword", INITIAL_PASSWORD,
                    "newPassword", INITIAL_PASSWORD,
                    "confirmPassword", INITIAL_PASSWORD
                ))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.errorCode").value("PASSWORD_UNCHANGED"));

        assertThat(userRepository.findById(customer.getId()).orElseThrow().getTokenVersion()).isZero();
    }

    private User createUserWithRole(String email, String fullName, String roleName) {
        User user = userRepository.save(User.builder()
            .email(email)
            .passwordHash(passwordEncoder.encode(INITIAL_PASSWORD))
            .fullName(fullName)
            .status(UserStatus.ACTIVE)
            .build());
        Role role = roleRepository.findByName(roleName).orElseThrow();
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), role.getId()))
            .user(user)
            .role(role)
            .build());
        return user;
    }
}
