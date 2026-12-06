package com.smartshop.modules.profile;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartshop.modules.user.entity.Role;
import com.smartshop.modules.user.entity.User;
import com.smartshop.modules.user.entity.UserRole;
import com.smartshop.modules.user.entity.UserRoleId;
import com.smartshop.modules.user.entity.UserStatus;
import com.smartshop.modules.user.repository.RoleRepository;
import com.smartshop.modules.user.repository.UserRepository;
import com.smartshop.modules.user.repository.UserRoleRepository;
import com.smartshop.modules.user.service.UserService;
import com.smartshop.security.JwtService;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class SocialProfileEditIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
            .webAppContextSetup(context)
            .apply(SecurityMockMvcConfigurers.springSecurity())
            .build();
    }

    private User createCustomer(String suffix) {
        String uid = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        User user = userRepository.save(User.builder()
            .email("edit_prof_" + suffix + "_" + uid + "@smartshop.local")
            .passwordHash("$2a$10$dummyhashvalue123456789012345678901234567890123456")
            .fullName("Original " + suffix)
            .username("orig_" + suffix + "_" + uid)
            .phone("0901112223")
            .bio("Original bio")
            .status(UserStatus.ACTIVE)
            .emailVerified(Boolean.TRUE)
            .build());

        Role customerRole = roleRepository.findByName("CUSTOMER")
            .orElseThrow(() -> new IllegalStateException("CUSTOMER role not seeded"));
        userRoleRepository.save(UserRole.builder()
            .id(new UserRoleId(user.getId(), customerRole.getId()))
            .user(user)
            .role(customerRole)
            .build());

        return user;
    }

    private String tokenFor(User user) {
        return jwtService.generateToken(user.getId(), user.getEmail(), List.of("CUSTOMER"), user.getTokenVersion());
    }

    @Test
    void userCanUpdateSocialProfileWithLowercaseUsernameAndSecurityFieldsStayUnchanged() throws Exception {
        User user = createCustomer("ok");
        String targetUsername = "New_Style." + UUID.randomUUID().toString().replace("-", "").substring(0, 6);
        String expectedLower = targetUsername.toLowerCase();

        Map<String, Object> body = Map.of(
            "fullName", "  Nguyễn Minh Anh  ",
            "username", "  " + targetUsername + "  ",
            "bio", "  Review đồ công nghệ  "
        );

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Nguyễn Minh Anh"))
            .andExpect(jsonPath("$.data.username").value(expectedLower))
            .andExpect(jsonPath("$.data.bio").value("Review đồ công nghệ"))
            .andExpect(jsonPath("$.data.phone").value("0901112223"))
            .andExpect(jsonPath("$.data.email").value(user.getEmail()))
            .andExpect(jsonPath("$.data.emailVerified").value(true));

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getEmail()).isEqualTo(user.getEmail());
        assertThat(reloaded.getPasswordHash()).isEqualTo(user.getPasswordHash());
        assertThat(reloaded.getTokenVersion()).isEqualTo(user.getTokenVersion());
        assertThat(reloaded.getEmailVerified()).isTrue();
    }

    @Test
    void blankBioIsNormalizedToNullAndTooLongBioIsRejected() throws Exception {
        User user = createCustomer("bio");

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Bio User",
                    "username", user.getUsername(),
                    "bio", "    "
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.bio").doesNotExist());

        User reloaded = userRepository.findById(user.getId()).orElseThrow();
        assertThat(reloaded.getBio()).isNull();

        // Restore bio, then omit bio field -> existing bio must be preserved
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Bio User",
                    "username", user.getUsername(),
                    "bio", "Restored bio"
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.bio").value("Restored bio"));

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Bio User Updated",
                    "username", user.getUsername()
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.bio").value("Restored bio"));

        // Explicit "bio": null must clear bio to NULL
        Map<String, Object> explicitNullBio = new HashMap<>();
        explicitNullBio.put("fullName", "Bio User Updated");
        explicitNullBio.put("username", user.getUsername());
        explicitNullBio.put("bio", null);

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(explicitNullBio)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.bio").doesNotExist());

        assertThat(userRepository.findById(user.getId()).orElseThrow().getBio()).isNull();

        // Empty string "" also clears bio
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Bio User Updated",
                    "username", user.getUsername(),
                    "bio", ""
                ))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.bio").doesNotExist());

        String tooLongBio = "a".repeat(501);
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "Bio User",
                    "username", user.getUsername(),
                    "bio", tooLongBio
                ))))
            .andExpect(status().isBadRequest());
    }

    @Test
    void duplicateAndInvalidUsernamesAreRejectedWithClearErrors() throws Exception {
        User user1 = createCustomer("u1");
        User user2 = createCustomer("u2");

        // Duplicate username owned by user1
        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user2))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                    "fullName", "User Two",
                    "username", user1.getUsername().toUpperCase()
                ))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.errorCode").value("USERNAME_ALREADY_TAKEN"));

        // Invalid usernames: too short, invalid char, blank
        for (String badUsername : List.of("ab", "bad@name", "has space", "   ")) {
            mockMvc.perform(put("/api/v1/users/me")
                    .header("Authorization", "Bearer " + tokenFor(user2))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(objectMapper.writeValueAsString(Map.of(
                        "fullName", "User Two",
                        "username", badUsername
                    ))))
                .andExpect(status().isBadRequest());
        }
    }

    @Test
    void guestCannotUpdateProfileAndLegacyAccountPayloadPreservesSocialFields() throws Exception {
        mockMvc.perform(put("/api/v1/users/me")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("fullName", "Guest"))))
            .andExpect(status().isUnauthorized());

        User user = createCustomer("legacy");
        Map<String, Object> legacyPayload = new HashMap<>();
        legacyPayload.put("fullName", "Updated Account Name");
        legacyPayload.put("phone", "0988776655");

        mockMvc.perform(put("/api/v1/users/me")
                .header("Authorization", "Bearer " + tokenFor(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(legacyPayload)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.fullName").value("Updated Account Name"))
            .andExpect(jsonPath("$.data.phone").value("0988776655"))
            .andExpect(jsonPath("$.data.username").value(user.getUsername()))
            .andExpect(jsonPath("$.data.bio").value("Original bio"));
    }

    @Test
    void concurrentUsernameClaimAllowsOnlyOneWinner() throws Exception {
        User user1 = createCustomer("race1");
        User user2 = createCustomer("race2");
        String contestedUsername = "race_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

        String token1 = tokenFor(user1);
        String token2 = tokenFor(user2);
        String payload = objectMapper.writeValueAsString(Map.of(
            "fullName", "Race Winner",
            "username", contestedUsername
        ));

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Callable<Integer>> tasks = List.of(token1, token2).stream()
                .map(token -> (Callable<Integer>) () -> {
                    ready.countDown();
                    start.await(5, TimeUnit.SECONDS);
                    MvcResult result = mockMvc.perform(put("/api/v1/users/me")
                            .header("Authorization", "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(payload))
                        .andReturn();
                    return result.getResponse().getStatus();
                })
                .toList();

            List<Future<Integer>> futures = new ArrayList<>();
            for (Callable<Integer> task : tasks) {
                futures.add(pool.submit(task));
            }
            ready.await(5, TimeUnit.SECONDS);
            start.countDown();

            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(15, TimeUnit.SECONDS));
            }

            assertThat(statuses).containsExactlyInAnyOrder(200, 409);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void onlyUsernameUniqueConstraintViolationMapsToUsernameConflict() {
        DataIntegrityViolationException usernameViolation = new DataIntegrityViolationException(
            "duplicate",
            new ConstraintViolationException(
                "could not execute statement",
                new SQLException("Duplicate entry 'u1' for key 'uk_users_username'", "23000", 1062),
                "uk_users_username"
            )
        );
        DataIntegrityViolationException emailViolation = new DataIntegrityViolationException(
            "duplicate",
            new ConstraintViolationException(
                "could not execute statement",
                new SQLException("Duplicate entry 'a@b.c' for key 'uk_users_email'", "23000", 1062),
                "uk_users_email"
            )
        );
        DataIntegrityViolationException genericIntegrityViolation = new DataIntegrityViolationException(
            "not-null property references a null or transient value"
        );

        assertThat(UserService.isUsernameUniqueConstraintViolation(usernameViolation)).isTrue();
        assertThat(UserService.isUsernameUniqueConstraintViolation(emailViolation)).isFalse();
        assertThat(UserService.isUsernameUniqueConstraintViolation(genericIntegrityViolation)).isFalse();
    }
}
