package com.karan.studysessiontracker;

import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.OAuthLoginException;
import com.karan.studysessiontracker.repository.UserIdentityRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.service.OAuthAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Social sign-in with both providers configured (with dummy credentials; no call leaves the machine). */
@SpringBootTest(properties = {
        "app.oauth.google.client-id=test-google-id",
        "app.oauth.google.client-secret=test-google-secret",
        "app.oauth.github.client-id=test-github-id",
        "app.oauth.github.client-secret=test-github-secret"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OAuthLoginIntegrationTest {

    private static final ClientInfo CLIENT = new ClientInfo("127.0.0.1", "JUnit");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OAuthAccountService accountService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserIdentityRepository identityRepository;

    @Test
    void providersEndpoint_reportsBothAsAvailable() throws Exception {
        mockMvc.perform(get("/api/auth/providers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").value(true))
                .andExpect(jsonPath("$.github").value(true));
    }

    @Test
    void startingSignIn_redirectsToTheProvider_withOurCallbackAddress() throws Exception {
        mockMvc.perform(get("/api/oauth2/authorization/google"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://accounts.google.com/o/oauth2/v2/auth")))
                .andExpect(header().string("Location", org.hamcrest.Matchers.containsString(
                        "redirect_uri=http://localhost:5173/api/oauth2/callback/google")));

        mockMvc.perform(get("/api/oauth2/authorization/github"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", startsWith("https://github.com/login/oauth/authorize")));
    }

    @Test
    void apiCallsStillGetJson401_notALoginPageRedirect() throws Exception {
        mockMvc.perform(get("/api/subjects"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void firstSignIn_createsAVerifiedPasswordlessAccount_andLaterSignInsReuseIt() {
        User created = accountService.resolve("google", "g-100", "New.Person@Example.com", "New Person", CLIENT);

        assertEquals("new.person@example.com", created.getEmail());
        assertTrue(created.isEmailVerified());
        assertNull(created.getPassword());
        assertEquals(Role.USER, created.getRole());
        assertEquals("New Person", created.getDisplayName());

        // Same provider account again, even if its email changed meanwhile: same user.
        User again = accountService.resolve("google", "g-100", "changed@example.com", "New Person", CLIENT);
        assertEquals(created.getId(), again.getId());
        assertEquals(1, identityRepository.findByUser(again).size());
    }

    @Test
    void signIn_linksToAnExistingVerifiedAccountWithTheSameEmail_keepingItsPassword() {
        User existing = new User(null, "oauth_existing", "{argon2}hash", Role.USER);
        existing.setEmail("existing@example.com");
        existing.setEmailVerified(true);
        existing = userRepository.save(existing);

        User resolved = accountService.resolve("github", "gh-200", "existing@example.com", "Someone", CLIENT);

        assertEquals(existing.getId(), resolved.getId());
        assertEquals("{argon2}hash", resolved.getPassword());
    }

    @Test
    void signIn_onAnAccountThatNeverVerifiedThatEmail_discardsItsPassword() {
        User squatter = new User(null, "oauth_squatter", "{argon2}attacker-chosen", Role.USER);
        squatter.setEmail("victim@example.com");
        squatter.setEmailVerified(false);
        squatter = userRepository.save(squatter);

        User resolved = accountService.resolve("google", "g-300", "victim@example.com", "Victim", CLIENT);

        assertEquals(squatter.getId(), resolved.getId());
        assertNull(resolved.getPassword());
        assertTrue(resolved.isEmailVerified());
        assertEquals(1, resolved.getTokenVersion());
    }

    @Test
    void signIn_withoutAVerifiedEmail_isRefused() {
        OAuthLoginException e = assertThrows(OAuthLoginException.class,
                () -> accountService.resolve("github", "gh-400", null, "No Email", CLIENT));

        assertEquals("email_unavailable", e.getCode());
    }
}
