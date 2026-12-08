package com.smartshop.modules.auth;

import com.smartshop.common.exception.BusinessException;
import com.smartshop.modules.auth.dto.GoogleUserInfo;
import com.smartshop.modules.auth.service.GoogleOAuthClient;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "app.auth.google.enabled=true",
    "app.auth.google.client-id=test-google-client-id.apps.googleusercontent.com",
    "app.auth.google.client-secret=test-google-client-secret",
    "app.auth.google.redirect-uri=http://localhost:5173/auth/google/callback"
})
@Transactional
class GoogleAuthIntegrationTest {

    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private UserRoleRepository userRoleRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;

    @MockitoBean
    private GoogleOAuthClient googleOAuthClient;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private String fetchOAuthState() throws Exception {
        MvcResult urlRes = mockMvc.perform(get("/api/v1/auth/google/url"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.authorizationUrl").isString())
            .andExpect(jsonPath("$.data.state").isString())
            .andReturn();
        JsonNode data = objectMapper.readTree(urlRes.getResponse().getContentAsString()).path("data");
        String authUrl = data.path("authorizationUrl").asText();
        assertThat(authUrl).contains("accounts.google.com/o/oauth2/v2/auth");
        assertThat(authUrl).contains("client_id=test-google-client-id.apps.googleusercontent.com");
        assertThat(authUrl).contains("scope=openid%20email%20profile");
        return data.path("state").asText();
    }

    @Test
    void googleLoginCreatesNewCustomerAccount_issuesJwt_andAllowsAuthenticatedApisAndLogout() throws Exception {
        String state = fetchOAuthState();
        String email = "gnew-" + UUID.randomUUID() + "@gmail.com";
        String sub = "google-sub-" + UUID.randomUUID();

        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("valid-code-new"), anyString()))
            .thenReturn(new GoogleUserInfo(sub, email, true, "Google New User", "https://lh3.googleusercontent.com/avatar.png"));

        MvcResult loginRes = mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "valid-code-new", "state": "%s"}
                    """.formatted(state)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.data.accessToken").isString())
            .andExpect(jsonPath("$.data.user.email").value(email))
            .andExpect(jsonPath("$.data.user.fullName").value("Google New User"))
            .andExpect(jsonPath("$.data.user.roles[0]").value("CUSTOMER"))
            .andExpect(jsonPath("$.data.user.roles.length()").value(1))
            .andReturn();

        String accessToken = objectMapper.readTree(loginRes.getResponse().getContentAsString())
            .path("data").path("accessToken").asText();

        User created = userRepository.findByEmail(email).orElseThrow();
        assertThat(created.getGoogleSub()).isEqualTo(sub);
        assertThat(created.getEmailVerified()).isTrue();
        assertThat(created.getStatus()).isEqualTo(UserStatus.ACTIVE);

        // Issued JWT works on protected /api/v1/users/me and logout
        mockMvc.perform(get("/api/v1/users/me")
                .header("Authorization", "Bearer " + accessToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.email").value(email));

        mockMvc.perform(post("/api/v1/auth/logout")
                .header("Authorization", "Bearer " + accessToken))
            .andExpect(status().isOk());

        // Subsequent login with same Google sub logs into the same account
        String state2 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("valid-code-existing"), anyString()))
            .thenReturn(new GoogleUserInfo(sub, email, true, "Changed Name", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "valid-code-existing", "state": "%s"}
                    """.formatted(state2)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.id").value(created.getId()))
            .andExpect(jsonPath("$.data.user.fullName").value("Google New User"));
    }

    @Test
    void googleLoginLinksExistingEmailPasswordAccountSafelyWithoutOverwritingPasswordOrProfile() throws Exception {
        String email = "legacy-" + UUID.randomUUID() + "@test.com";
        String originalHash = passwordEncoder.encode("SecretPass@123");
        Role customerRole = roleRepository.findByName("CUSTOMER").orElseThrow();

        User existing = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(originalHash)
            .fullName("Traditional Name")
            .username("trad_" + UUID.randomUUID().toString().substring(0, 8))
            .status(UserStatus.ACTIVE)
            .emailVerified(true)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(existing.getId(), customerRole.getId()))
            .user(existing)
            .role(customerRole)
            .build());

        String state = fetchOAuthState();
        String sub = "google-sub-link-" + UUID.randomUUID();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("link-code"), anyString()))
            .thenReturn(new GoogleUserInfo(sub, email, true, "Google Display Name", "https://lh3.googleusercontent.com/new.png"));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "link-code", "state": "%s"}
                    """.formatted(state)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.id").value(existing.getId()))
            .andExpect(jsonPath("$.data.user.fullName").value("Traditional Name"));

        User linked = userRepository.findById(existing.getId()).orElseThrow();
        assertThat(linked.getGoogleSub()).isEqualTo(sub);
        assertThat(linked.getEmailVerified()).isTrue();
        assertThat(linked.getPasswordHash()).isEqualTo(originalHash);
        assertThat(linked.getFullName()).isEqualTo("Traditional Name");

        // Traditional email/password login continues to work
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email": "%s", "password": "SecretPass@123"}
                    """.formatted(email)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.id").value(existing.getId()));
    }

    @Test
    void googleLoginRejectsAutoLinkingToUnverifiedSmartShopAccount() throws Exception {
        String email = "unverified-local-" + UUID.randomUUID() + "@test.com";
        String originalHash = passwordEncoder.encode("SecretPass@123");
        Role customerRole = roleRepository.findByName("CUSTOMER").orElseThrow();

        User existingUnverified = userRepository.saveAndFlush(User.builder()
            .email(email)
            .passwordHash(originalHash)
            .fullName("Unverified Local User")
            .username("unv_" + UUID.randomUUID().toString().substring(0, 8))
            .status(UserStatus.ACTIVE)
            .emailVerified(false)
            .build());
        userRoleRepository.saveAndFlush(UserRole.builder()
            .id(new UserRoleId(existingUnverified.getId(), customerRole.getId()))
            .user(existingUnverified)
            .role(customerRole)
            .build());

        String state = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("unverified-link-code"), anyString()))
            .thenReturn(new GoogleUserInfo("google-sub-unv", email, true, "Google Name", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "unverified-link-code", "state": "%s"}
                    """.formatted(state)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("ACCOUNT_EMAIL_NOT_VERIFIED"));

        User unchanged = userRepository.findById(existingUnverified.getId()).orElseThrow();
        assertThat(unchanged.getGoogleSub()).isNull();
        assertThat(unchanged.getEmailVerified()).isFalse();
        assertThat(unchanged.getPasswordHash()).isEqualTo(originalHash);

        // Traditional email/password login still works
        mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email": "%s", "password": "SecretPass@123"}
                    """.formatted(email)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.user.id").value(existingUnverified.getId()));
    }

    @Test
    void googleLoginRejectsUnverifiedEmailInvalidStateInvalidTokenMismatchAndLockedOrDeletedUsers() throws Exception {
        // 1. Tampered/invalid OAuth state -> 401 GOOGLE_OAUTH_STATE_INVALID
        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "some-code", "state": "tampered.state.token"}
                    """))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.errorCode").value("GOOGLE_OAUTH_STATE_INVALID"));

        // 2. Unverified Google email -> 403 GOOGLE_EMAIL_NOT_VERIFIED
        String state1 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("unverified-code"), anyString()))
            .thenReturn(new GoogleUserInfo("sub-unverified", "unverified-" + UUID.randomUUID() + "@gmail.com", false, "Unverified", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "unverified-code", "state": "%s"}
                    """.formatted(state1)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("GOOGLE_EMAIL_NOT_VERIFIED"));

        // 3. Invalid/expired Google code or token -> 401 GOOGLE_TOKEN_INVALID
        String state2 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("bad-token-code"), anyString()))
            .thenThrow(new BusinessException(HttpStatus.UNAUTHORIZED, "GOOGLE_TOKEN_INVALID", "Invalid or expired Google ID token"));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "bad-token-code", "state": "%s"}
                    """.formatted(state2)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.errorCode").value("GOOGLE_TOKEN_INVALID"));

        // 4. Locked user -> 403 ACCOUNT_NOT_ACTIVE
        String lockedEmail = "locked-" + UUID.randomUUID() + "@gmail.com";
        userRepository.saveAndFlush(User.builder()
            .email(lockedEmail)
            .passwordHash(passwordEncoder.encode("Pass@123"))
            .fullName("Locked User")
            .status(UserStatus.LOCKED)
            .googleSub("sub-locked-" + UUID.randomUUID())
            .build());

        String state3 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("locked-code"), anyString()))
            .thenReturn(new GoogleUserInfo("sub-locked-other", lockedEmail, true, "Locked User", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "locked-code", "state": "%s"}
                    """.formatted(state3)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCOUNT_NOT_ACTIVE"));

        // 5. Soft-deleted user -> 403 ACCOUNT_NOT_ACTIVE
        String deletedEmail = "deleted-" + UUID.randomUUID() + "@gmail.com";
        userRepository.saveAndFlush(User.builder()
            .email(deletedEmail)
            .passwordHash(passwordEncoder.encode("Pass@123"))
            .fullName("Deleted User")
            .status(UserStatus.ACTIVE)
            .deletedAt(LocalDateTime.now())
            .build());

        String state4 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("deleted-code"), anyString()))
            .thenReturn(new GoogleUserInfo("sub-deleted-" + UUID.randomUUID(), deletedEmail, true, "Deleted User", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "deleted-code", "state": "%s"}
                    """.formatted(state4)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.errorCode").value("ACCOUNT_NOT_ACTIVE"));

        // 6. Email already linked to a different Google sub -> 409 GOOGLE_ACCOUNT_MISMATCH
        String mismatchEmail = "mismatch-" + UUID.randomUUID() + "@gmail.com";
        userRepository.saveAndFlush(User.builder()
            .email(mismatchEmail)
            .passwordHash(passwordEncoder.encode("Pass@123"))
            .fullName("Mismatch User")
            .status(UserStatus.ACTIVE)
            .emailVerified(true)
            .googleSub("original-google-sub")
            .build());

        String state5 = fetchOAuthState();
        when(googleOAuthClient.exchangeCodeAndVerifyIdToken(eq("mismatch-code"), anyString()))
            .thenReturn(new GoogleUserInfo("different-google-sub", mismatchEmail, true, "Mismatch User", null));

        mockMvc.perform(post("/api/v1/auth/google/callback")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"code": "mismatch-code", "state": "%s"}
                    """.formatted(state5)))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("GOOGLE_ACCOUNT_MISMATCH"));
    }
}
