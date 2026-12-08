package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.SpotifyAccount;
import com.karan.studysessiontracker.repository.SpotifyAccountRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.TokenCipher;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The Spotify connection flow, with a local server standing in for Spotify's accounts and API hosts. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SpotifyIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final List<String> TOKEN_REQUESTS = new CopyOnWriteArrayList<>();
    private static final List<String> TOKEN_AUTH_HEADERS = new CopyOnWriteArrayList<>();
    private static volatile String product = "premium";
    private static final HttpServer SPOTIFY = startFakeSpotify();

    private static HttpServer startFakeSpotify() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/token", exchange -> {
                TOKEN_REQUESTS.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                TOKEN_AUTH_HEADERS.add(exchange.getRequestHeaders().getFirst("Authorization"));
                respond(exchange, "{\"access_token\":\"access-" + TOKEN_REQUESTS.size()
                        + "\",\"refresh_token\":\"refresh-secret-value\",\"expires_in\":3600,\"token_type\":\"Bearer\"}");
            });
            server.createContext("/v1/me", exchange ->
                    respond(exchange, "{\"id\":\"spotify-user-1\",\"display_name\":\"Karan S\",\"product\":\"" + product + "\"}"));
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void respond(com.sun.net.httpserver.HttpExchange exchange, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(200, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @DynamicPropertySource
    static void spotifyProperties(DynamicPropertyRegistry registry) {
        String base = "http://127.0.0.1:" + SPOTIFY.getAddress().getPort();
        registry.add("app.spotify.client-id", () -> "test-client-id");
        registry.add("app.spotify.client-secret", () -> "test-client-secret");
        registry.add("app.spotify.accounts-url", () -> base);
        registry.add("app.spotify.api-url", () -> base);
    }

    @AfterAll
    static void stopFakeSpotify() {
        SPOTIFY.stop(0);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SpotifyAccountRepository accountRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenCipher cipher;

    private String username;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        product = "premium";
        username = "spotify_user" + COUNTER.incrementAndGet();
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"correct-horse-battery\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        token = JsonPath.read(response, "$.token");
    }

    @Test
    void connecting_storesTheRefreshTokenEncrypted_andReportsThePremiumAccount() throws Exception {
        mockMvc.perform(auth(get("/api/spotify/status")))
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.connected").value(false));

        Map<String, String> query = queryOf(connectUrl());
        assertEquals("test-client-id", query.get("client_id"));
        assertEquals("code", query.get("response_type"));
        assertEquals("http://127.0.0.1:8080/api/spotify/callback", query.get("redirect_uri"));
        assertTrue(query.get("scope").contains("streaming"));
        String state = query.get("state");
        int tokenCallsBefore = TOKEN_REQUESTS.size();

        // Spotify sends the browser back without our login: no Authorization header here.
        mockMvc.perform(get("/api/spotify/callback").param("code", "the-code").param("state", state))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=connected"));

        // The server authenticated to Spotify with the client secret and sent the one-time code.
        String sent = TOKEN_REQUESTS.get(tokenCallsBefore);
        assertTrue(sent.contains("grant_type=authorization_code") && sent.contains("code=the-code"));
        assertEquals("Basic " + Base64.getEncoder().encodeToString("test-client-id:test-client-secret".getBytes()),
                TOKEN_AUTH_HEADERS.get(tokenCallsBefore));

        mockMvc.perform(auth(get("/api/spotify/status")))
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.displayName").value("Karan S"))
                .andExpect(jsonPath("$.premium").value(true));

        SpotifyAccount stored = accountRepository.findByUser(userRepository.findByUsername(username).orElseThrow()).orElseThrow();
        assertTrue(stored.getRefreshTokenEncrypted().startsWith("v1:"));
        assertFalse(stored.getRefreshTokenEncrypted().contains("refresh-secret-value"));
        assertEquals("refresh-secret-value", cipher.decrypt(stored.getRefreshTokenEncrypted()));

        // The player token is the one obtained while connecting; no second call to Spotify is needed yet.
        mockMvc.perform(auth(get("/api/spotify/token")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").value("access-" + (tokenCallsBefore + 1)))
                .andExpect(jsonPath("$.expiresInSeconds").isNumber());
        assertEquals(tokenCallsBefore + 1, TOKEN_REQUESTS.size());
    }

    @Test
    void theStateValue_isRequired_singleUse_andTiedToTheUserWhoAsked() throws Exception {
        String state = queryOf(connectUrl()).get("state");

        mockMvc.perform(get("/api/spotify/callback").param("code", "c").param("state", "made-up-state"))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=failed"));
        mockMvc.perform(get("/api/spotify/callback").param("code", "c"))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=failed"));

        mockMvc.perform(get("/api/spotify/callback").param("code", "c").param("state", state))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=connected"));
        mockMvc.perform(get("/api/spotify/callback").param("code", "c").param("state", state))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=failed"));

        assertTrue(accountRepository.findByUser(userRepository.findByUsername(username).orElseThrow()).isPresent());
    }

    @Test
    void decliningAtSpotify_changesNothing() throws Exception {
        String state = queryOf(connectUrl()).get("state");

        mockMvc.perform(get("/api/spotify/callback").param("error", "access_denied").param("state", state))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=declined"));
        mockMvc.perform(auth(get("/api/spotify/status"))).andExpect(jsonPath("$.connected").value(false));
    }

    @Test
    void aFreeAccount_connectsButIsNotPremium_andDisconnectingRemovesIt() throws Exception {
        product = "free";
        String state = queryOf(connectUrl()).get("state");
        mockMvc.perform(get("/api/spotify/callback").param("code", "c").param("state", state))
                .andExpect(redirectedUrl("http://localhost:5173/settings?spotify=connected"));

        mockMvc.perform(auth(get("/api/spotify/status")))
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.premium").value(false));

        mockMvc.perform(auth(delete("/api/spotify"))).andExpect(status().isNoContent());
        mockMvc.perform(auth(get("/api/spotify/status"))).andExpect(jsonPath("$.connected").value(false));
        mockMvc.perform(auth(get("/api/spotify/token")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Connect your Spotify account")));
    }

    @Test
    void everythingExceptTheCallback_needsALogin() throws Exception {
        mockMvc.perform(get("/api/spotify/status")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/spotify/connect")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/spotify/token")).andExpect(status().isUnauthorized());
    }

    private String connectUrl() throws Exception {
        String response = mockMvc.perform(auth(get("/api/spotify/connect")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(response, "$.message");
        assertTrue(url.startsWith("http://127.0.0.1:" + SPOTIFY.getAddress().getPort() + "/authorize?"), url);
        return url;
    }

    private static Map<String, String> queryOf(String url) {
        return Arrays.stream(URI.create(url).getRawQuery().split("&"))
                .map(pair -> pair.split("=", 2))
                .collect(Collectors.toMap(pair -> pair[0], pair -> URLDecoder.decode(pair[1], StandardCharsets.UTF_8)));
    }

    private MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", "Bearer " + token);
    }
}
