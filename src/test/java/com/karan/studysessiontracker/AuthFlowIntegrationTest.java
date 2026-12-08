package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.RefreshToken;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.RefreshTokenRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.RefreshCookies;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Drives the real HTTP layer, security chain and an in-memory database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "correct-horse-battery";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RefreshTokenRepository refreshTokenRepository;

    @Test
    void register_thenUseProtectedEndpoints_andIsDeniedAdminArea() throws Exception {
        MvcResult registered = register("flow1");
        String token = accessToken(registered);

        Cookie cookie = registered.getResponse().getCookie(RefreshCookies.NAME);
        assertNotNull(cookie);
        assertTrue(cookie.isHttpOnly());
        assertEquals("/api/auth", cookie.getPath());
        assertEquals("Strict", cookie.getAttribute("SameSite"));

        mockMvc.perform(get("/api/account/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("flow1"))
                .andExpect(jsonPath("$.email").value("flow1@example.com"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.emailVerified").value(false))
                .andExpect(jsonPath("$.onboarded").value(false));

        mockMvc.perform(get("/api/subjects")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/subjects").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void passwordIsStoredAsArgon2() throws Exception {
        register("flow2");

        User user = userRepository.findByUsername("flow2").orElseThrow();
        assertTrue(user.getPassword().startsWith("{argon2}"), "expected an Argon2 hash but was: " + user.getPassword());
    }

    @Test
    void refresh_rotatesTheToken_andReuseOfAnOldTokenEndsTheSession() throws Exception {
        Cookie first = register("flow3").getResponse().getCookie(RefreshCookies.NAME);

        MvcResult refreshed = mockMvc.perform(post("/api/auth/refresh").cookie(first))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn();
        Cookie second = refreshed.getResponse().getCookie(RefreshCookies.NAME);
        assertNotEquals(first.getValue(), second.getValue());

        // Replayed straight away (another tab racing): refused, but the session survives.
        mockMvc.perform(post("/api/auth/refresh").cookie(first)).andExpect(status().isUnauthorized());
        Cookie third = mockMvc.perform(post("/api/auth/refresh").cookie(second))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie(RefreshCookies.NAME);

        // Replayed long after it was replaced: treated as theft, the whole session is revoked.
        for (RefreshToken token : refreshTokenRepository.findAll()) {
            if (token.getReplacedAt() != null) {
                token.setReplacedAt(Instant.now().minusSeconds(60));
                refreshTokenRepository.save(token);
            }
        }
        mockMvc.perform(post("/api/auth/refresh").cookie(first)).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(third)).andExpect(status().isUnauthorized());
    }

    @Test
    void refresh_withoutCookie_isUnauthorized() throws Exception {
        mockMvc.perform(post("/api/auth/refresh")).andExpect(status().isUnauthorized());
    }

    @Test
    void logout_revokesTheRefreshToken() throws Exception {
        Cookie cookie = register("flow4").getResponse().getCookie(RefreshCookies.NAME);

        mockMvc.perform(post("/api/auth/logout").cookie(cookie)).andExpect(status().isNoContent());
        mockMvc.perform(post("/api/auth/refresh").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void login_worksWithUsernameOrEmail_andLocksAfterRepeatedWrongPasswords() throws Exception {
        register("flow5");

        login("flow5", PASSWORD).andExpect(status().isOk());
        login("FLOW5@example.com", PASSWORD).andExpect(status().isOk());

        for (int i = 0; i < 5; i++) {
            login("flow5", "definitely-wrong").andExpect(status().isUnauthorized());
        }
        login("flow5", PASSWORD).andExpect(status().isLocked());
    }

    @Test
    void suspendedUser_isRejectedEvenWithAValidAccessToken() throws Exception {
        String token = accessToken(register("flow6"));

        User user = userRepository.findByUsername("flow6").orElseThrow();
        user.setStatus(AccountStatus.SUSPENDED);
        userRepository.save(user);

        mockMvc.perform(get("/api/account/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
        login("flow6", PASSWORD).andExpect(status().isForbidden());
    }

    @Test
    void legacyBcryptHash_stillLogsIn_andIsUpgradedToArgon2() throws Exception {
        User legacy = new User(null, "legacy1", new BCryptPasswordEncoder().encode("old-password-1"), Role.USER);
        userRepository.save(legacy);

        login("legacy1", "old-password-1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").doesNotExist());

        String stored = userRepository.findByUsername("legacy1").orElseThrow().getPassword();
        assertTrue(stored.startsWith("{argon2}"), "expected the hash to be upgraded but was: " + stored);

        login("legacy1", "old-password-1").andExpect(status().isOk());
    }

    @Test
    void register_rejectsWeakPasswordAndDuplicateEmail() throws Exception {
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("flow7", "flow7@example.com", "short")))
                .andExpect(status().isBadRequest());

        register("flow8");
        mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson("flow9", "flow8@example.com", PASSWORD)))
                .andExpect(status().isConflict());
    }

    @Test
    void changePassword_signsOutOtherSessions_andOldAccessTokenStopsWorking() throws Exception {
        MvcResult registered = register("flow10");
        String oldToken = accessToken(registered);
        Cookie oldCookie = registered.getResponse().getCookie(RefreshCookies.NAME);

        MvcResult changed = mockMvc.perform(post("/api/account/password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"another-long-secret\"}"))
                .andExpect(status().isOk())
                .andReturn();

        mockMvc.perform(get("/api/account/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/refresh").cookie(oldCookie)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/account/me").header("Authorization", "Bearer " + accessToken(changed)))
                .andExpect(status().isOk());

        login("flow10", PASSWORD).andExpect(status().isUnauthorized());
        login("flow10", "another-long-secret").andExpect(status().isOk());
    }

    private MvcResult register(String username) throws Exception {
        return mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(username, username + "@example.com", PASSWORD)))
                .andExpect(status().isOk())
                .andReturn();
    }

    private org.springframework.test.web.servlet.ResultActions login(String identifier, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"identifier\":\"" + identifier + "\",\"password\":\"" + password + "\"}"));
    }

    private static String registerJson(String username, String email, String password) {
        return "{\"username\":\"" + username + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String accessToken(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.token");
    }
}
