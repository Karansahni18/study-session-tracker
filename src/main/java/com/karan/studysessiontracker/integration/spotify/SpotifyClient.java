package com.karan.studysessiontracker.integration.spotify;

import com.karan.studysessiontracker.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * The few Spotify calls the server makes itself: the OAuth token exchange and refresh (which need
 * the client secret, so they cannot happen in the browser) and reading the connected account's profile.
 * Playback is controlled from the browser with the short-lived access token.
 */
@Component
public class SpotifyClient {

    private static final Logger log = LoggerFactory.getLogger(SpotifyClient.class);

    /** What the in-site player needs: playing in the browser, reading and controlling playback, listing playlists. */
    public static final String SCOPES = String.join(" ",
            "streaming", "user-read-email", "user-read-private",
            "user-read-playback-state", "user-modify-playback-state",
            "playlist-read-private", "playlist-read-collaborative");

    /** @param refreshToken null when Spotify did not issue a new one (a refresh usually keeps the old one) */
    public record Tokens(String accessToken, String refreshToken, int expiresInSeconds) {
    }

    /** @param product "premium", "free" or "open" */
    public record Profile(String id, String displayName, String product) {
    }

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String accountsUrl;
    private final String apiUrl;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    public SpotifyClient(AppProperties properties, JsonMapper json) {
        this(properties.spotify().clientId(), properties.spotify().clientSecret(), properties.spotify().redirectUri(),
                properties.spotify().accountsUrl(), properties.spotify().apiUrl(), json);
    }

    public SpotifyClient(String clientId, String clientSecret, String redirectUri,
                         String accountsUrl, String apiUrl, JsonMapper json) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.accountsUrl = accountsUrl.replaceAll("/+$", "");
        this.apiUrl = apiUrl.replaceAll("/+$", "");
        this.json = json;
    }

    public boolean isConfigured() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    /** The Spotify page where the user approves the connection. */
    public String authorizeUrl(String state) {
        return accountsUrl + "/authorize?" + form(Map.of(
                "client_id", clientId,
                "response_type", "code",
                "redirect_uri", redirectUri,
                "scope", SCOPES,
                "state", state));
    }

    /** Trades the one-time code from the redirect for tokens. */
    public Tokens exchangeCode(String code) {
        return token(Map.of("grant_type", "authorization_code", "code", code, "redirect_uri", redirectUri));
    }

    public Tokens refresh(String refreshToken) {
        return token(Map.of("grant_type", "refresh_token", "refresh_token", refreshToken));
    }

    public Profile profile(String accessToken) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl + "/v1/me"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + accessToken)
                .GET()
                .build();
        JsonNode node = send(request, "read the Spotify profile");
        return new Profile(node.path("id").asString(""),
                node.path("display_name").isString() ? node.path("display_name").asString() : null,
                node.path("product").isString() ? node.path("product").asString() : null);
    }

    private Tokens token(Map<String, String> fields) {
        String basic = Base64.getEncoder()
                .encodeToString((clientId + ":" + clientSecret).getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create(accountsUrl + "/api/token"))
                .timeout(Duration.ofSeconds(20))
                .header("Authorization", "Basic " + basic)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form(fields)))
                .build();

        JsonNode node = send(request, "get a token from Spotify");
        String accessToken = node.path("access_token").asString("");
        if (accessToken.isBlank()) {
            throw new SpotifyException("Spotify did not return an access token", false);
        }
        return new Tokens(accessToken,
                node.path("refresh_token").isString() ? node.path("refresh_token").asString() : null,
                node.path("expires_in").asInt(3600));
    }

    private JsonNode send(HttpRequest request, String action) {
        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new SpotifyException("Could not reach Spotify. Please try again", false);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new SpotifyException("The request to Spotify was interrupted", false);
        }

        if (response.statusCode() / 100 != 2) {
            // Never log the request: it carries the client secret or a user's token.
            log.warn("Spotify answered {} when trying to {}: {}", response.statusCode(), action,
                    response.body().substring(0, Math.min(200, response.body().length())));
            // 400 invalid_grant means the user revoked access or the refresh token is no longer valid.
            boolean revoked = response.statusCode() == 400 && response.body().contains("invalid_grant");
            throw new SpotifyException(revoked
                    ? "Spotify no longer accepts this connection. Please connect again"
                    : "Spotify refused the request (" + response.statusCode() + ")", revoked);
        }
        try {
            return json.readTree(response.body());
        } catch (JacksonException e) {
            throw new SpotifyException("Spotify sent an unreadable answer", false);
        }
    }

    private static String form(Map<String, String> fields) {
        return fields.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> entry.getKey() + "=" + URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
    }

    /** The message is written for the end user. */
    public static class SpotifyException extends RuntimeException {

        private final boolean connectionRevoked;

        public SpotifyException(String message, boolean connectionRevoked) {
            super(message);
            this.connectionRevoked = connectionRevoked;
        }

        /** True when the stored refresh token is dead and the account should be treated as disconnected. */
        public boolean isConnectionRevoked() {
            return connectionRevoked;
        }
    }
}
