package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.RefreshCookies;
import com.karan.studysessiontracker.security.Totp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Two-factor sign-in, data export and account deletion over HTTP. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TwoFactorAndAccountIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final String PASSWORD = "correct-horse-battery";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    private String username;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        username = "tfa_user" + COUNTER.incrementAndGet();
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(response, "$.token");
    }

    @Test
    void twoFactor_fullJourney_setUpSignInRecoveryCodeAndTurnOff() throws Exception {
        // Set-up returns a secret; nothing is enforced until a code from the app is confirmed.
        String setup = mockMvc.perform(auth(post("/api/account/2fa/setup")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.otpauthUri").value(containsString("otpauth://totp/")))
                .andReturn().getResponse().getContentAsString();
        String secret = JsonPath.read(setup, "$.secret");
        login().andExpect(jsonPath("$.token").isNotEmpty());

        json(auth(post("/api/account/2fa/enable")), "{\"code\":\"000000\"}").andExpect(status().isBadRequest());

        long step = System.currentTimeMillis() / 1000 / Totp.STEP_SECONDS;
        String enabled = json(auth(post("/api/account/2fa/enable")), "{\"code\":\"" + Totp.code(secret, step) + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recoveryCodes.length()").value(8))
                .andReturn().getResponse().getContentAsString();
        List<String> recoveryCodes = JsonPath.read(enabled, "$.recoveryCodes");

        mockMvc.perform(auth(get("/api/account/me"))).andExpect(jsonPath("$.twoFactorEnabled").value(true));
        // The secret is stored encrypted, not as shown to the user.
        User stored = userRepository.findByUsername(username).orElseThrow();
        assertTrue(stored.getTotpSecretEncrypted().startsWith("v1:"));
        assertFalse(stored.getTotpSecretEncrypted().contains(secret));

        // The password alone now yields only a challenge: no token, no session cookie.
        MvcResult challenged = login()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.twoFactorRequired").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andReturn();
        assertNull(challenged.getResponse().getCookie(RefreshCookies.NAME));
        String challenge = JsonPath.read(challenged.getResponse().getContentAsString(), "$.challenge");

        // The challenge is not an access token.
        mockMvc.perform(get("/api/account/me").header("Authorization", "Bearer " + challenge))
                .andExpect(status().isUnauthorized());

        secondFactor(challenge, "123456").andExpect(status().isUnauthorized());
        // The code used during set-up cannot be replayed...
        secondFactor(challenge, Totp.code(secret, step)).andExpect(status().isUnauthorized());
        // ...but the next one works, and completes the sign-in.
        MvcResult signedIn = secondFactor(challenge, Totp.code(secret, step + 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.twoFactorEnabled").value(true))
                .andReturn();
        assertTrue(signedIn.getResponse().getCookie(RefreshCookies.NAME).getValue().length() > 20);

        // A recovery code stands in for the app once, and only once.
        String second = JsonPath.read(login().andReturn().getResponse().getContentAsString(), "$.challenge");
        secondFactor(second, recoveryCodes.get(0)).andExpect(status().isOk());
        String third = JsonPath.read(login().andReturn().getResponse().getContentAsString(), "$.challenge");
        secondFactor(third, recoveryCodes.get(0)).andExpect(status().isUnauthorized());
        mockMvc.perform(auth(get("/api/account/2fa")))
                .andExpect(jsonPath("$.enabled").value(true))
                .andExpect(jsonPath("$.recoveryCodesLeft").value(7));

        // Turning it off needs a valid code too.
        json(auth(post("/api/account/2fa/disable")), "{\"code\":\"000000\"}").andExpect(status().isBadRequest());
        json(auth(post("/api/account/2fa/disable")), "{\"code\":\"" + recoveryCodes.get(1) + "\"}").andExpect(status().isNoContent());
        login().andExpect(jsonPath("$.token").isNotEmpty()).andExpect(jsonPath("$.twoFactorRequired").value(false));
    }

    @Test
    void aMadeUpChallenge_isRejected() throws Exception {
        secondFactor("not-a-token", "123456").andExpect(status().isUnauthorized());
        // A real access token is not a challenge either.
        secondFactor(token, "123456").andExpect(status().isUnauthorized());
    }

    @Test
    void export_containsTheUsersOwnData_andNoSecrets() throws Exception {
        String subject = json(auth(post("/api/subjects")), "{\"name\":\"History\"}").andReturn().getResponse().getContentAsString();
        int subjectId = JsonPath.read(subject, "$.id");
        json(auth(post("/api/sessions")), "{\"topic\":\"Mughal empire\",\"durationMinutes\":40,\"sessionDate\":\""
                + LocalDate.now() + "\",\"notes\":\"Akbar\",\"subjectId\":" + subjectId + "}").andExpect(status().isOk());
        json(auth(post("/api/tasks")), "{\"title\":\"Revise dates\",\"autoReset\":true,\"reminderEnabled\":false}").andExpect(status().isOk());

        String body = mockMvc.perform(auth(get("/api/account/export")))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(jsonPath("$.profile.username").value(username))
                .andExpect(jsonPath("$.subjects[0].name").value("History"))
                .andExpect(jsonPath("$.studySessions[0].topic").value("Mughal empire"))
                .andExpect(jsonPath("$.studySessions[0].minutes").value(40))
                .andExpect(jsonPath("$.tasks[0].title").value("Revise dates"))
                .andReturn().getResponse().getContentAsString();

        assertFalse(body.contains("argon2"), "the password hash must not be exported");
        // "hasPassword": true is fine; a field holding the password or its hash is not.
        assertFalse(body.contains("\"password\""), "no password field should be present");
        assertFalse(body.contains("totpSecret") || body.contains("refreshToken"), "no stored secrets should be present");
    }

    @Test
    void deletingYourAccount_needsThePassword_andRemovesEverything() throws Exception {
        json(auth(post("/api/subjects")), "{\"name\":\"To be deleted\"}").andExpect(status().isOk());

        json(auth(post("/api/account/delete")), "{\"currentPassword\":\"wrong-password-here\"}").andExpect(status().isBadRequest());
        json(auth(post("/api/account/delete")), "{}").andExpect(status().isBadRequest());
        assertTrue(userRepository.findByUsername(username).isPresent());

        json(auth(post("/api/account/delete")), "{\"currentPassword\":\"" + PASSWORD + "\"}").andExpect(status().isNoContent());

        assertFalse(userRepository.findByUsername(username).isPresent());
        mockMvc.perform(auth(get("/api/account/me"))).andExpect(status().isUnauthorized());
        login().andExpect(status().isUnauthorized());
    }

    @Test
    void theSuperAdmin_cannotDeleteTheirOwnAccount() throws Exception {
        User user = userRepository.findByUsername(username).orElseThrow();
        user.setRole(Role.SUPER_ADMIN);
        userRepository.save(user);

        json(auth(post("/api/account/delete")), "{\"currentPassword\":\"" + PASSWORD + "\"}").andExpect(status().isForbidden());
        assertEquals(Role.SUPER_ADMIN, userRepository.findByUsername(username).orElseThrow().getRole());
    }

    private ResultActions login() throws Exception {
        return json(post("/api/auth/login"), "{\"identifier\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}");
    }

    private ResultActions secondFactor(String challenge, String code) throws Exception {
        return json(post("/api/auth/2fa"), "{\"challenge\":\"" + challenge + "\",\"code\":\"" + code + "\"}");
    }

    private ResultActions json(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mockMvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }
}
