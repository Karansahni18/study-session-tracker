package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.SpotifyAccount;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.FeatureUnavailableException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.integration.spotify.SpotifyClient;
import com.karan.studysessiontracker.integration.spotify.SpotifyClient.Profile;
import com.karan.studysessiontracker.integration.spotify.SpotifyClient.SpotifyException;
import com.karan.studysessiontracker.integration.spotify.SpotifyClient.Tokens;
import com.karan.studysessiontracker.repository.SpotifyAccountRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.TokenCipher;
import com.karan.studysessiontracker.security.TokenHasher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Connecting a user's Spotify account and handing their browser short-lived playback tokens.
 * <p>
 * The long-lived refresh token never leaves the server and is stored encrypted. The browser only
 * ever receives an access token that Spotify expires after about an hour.
 */
@Service
public class SpotifyService {

    static final Duration STATE_LIFETIME = Duration.ofMinutes(10);
    /** A cached access token is replaced this long before Spotify would expire it. */
    static final Duration EXPIRY_MARGIN = Duration.ofMinutes(2);

    /** @param premium only Premium accounts can play full tracks through the in-site player */
    public record Status(boolean configured, boolean connected, String displayName, boolean premium) {
    }

    public record AccessToken(String accessToken, long expiresInSeconds) {
    }

    private record PendingState(Long userId, Instant expiresAt) {
    }

    private record CachedToken(String accessToken, Instant expiresAt) {
    }

    private final SpotifyClient client;
    private final SpotifyAccountRepository accountRepository;
    private final UserRepository userRepository;
    private final TokenCipher cipher;
    private final Clock clock;

    /** "state" values handed out and not yet used. Held in memory: fine for one server. */
    private final Map<String, PendingState> pendingStates = new ConcurrentHashMap<>();
    private final Map<Long, CachedToken> accessTokens = new ConcurrentHashMap<>();

    public SpotifyService(SpotifyClient client, SpotifyAccountRepository accountRepository,
                          UserRepository userRepository, TokenCipher cipher, Clock clock) {
        this.client = client;
        this.accountRepository = accountRepository;
        this.userRepository = userRepository;
        this.cipher = cipher;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Status status(User user) {
        Optional<SpotifyAccount> account = accountRepository.findByUser(user);
        return new Status(client.isConfigured(), account.isPresent(),
                account.map(SpotifyAccount::getDisplayName).orElse(null),
                account.map(SpotifyAccount::isPremium).orElse(false));
    }

    /**
     * Starts the connection: returns the Spotify page to send the browser to.
     * The random "state" in that URL is remembered against this user, because when Spotify sends
     * the browser back it arrives without the app's own login.
     */
    public String beginConnect(User user) {
        requireConfigured();
        Instant now = clock.instant();
        pendingStates.values().removeIf(pending -> pending.expiresAt().isBefore(now));

        String state = TokenHasher.newToken();
        pendingStates.put(state, new PendingState(user.getId(), now.plus(STATE_LIFETIME)));
        return client.authorizeUrl(state);
    }

    /**
     * Finishes the connection after Spotify redirected back.
     *
     * @throws BadRequestException if the state is unknown, expired or already used
     */
    @Transactional
    public void completeConnect(String state, String code) {
        requireConfigured();
        PendingState pending = state == null ? null : pendingStates.remove(state);
        if (pending == null || pending.expiresAt().isBefore(clock.instant())) {
            throw new BadRequestException("This Spotify sign-in link has expired. Please try connecting again");
        }
        User user = userRepository.findById(pending.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Tokens tokens;
        Profile profile;
        try {
            tokens = client.exchangeCode(code);
            profile = client.profile(tokens.accessToken());
        } catch (SpotifyException e) {
            throw new FeatureUnavailableException(e.getMessage());
        }
        if (tokens.refreshToken() == null) {
            throw new FeatureUnavailableException("Spotify did not grant ongoing access. Please try connecting again");
        }

        SpotifyAccount account = accountRepository.findByUser(user).orElseGet(SpotifyAccount::new);
        account.setUser(user);
        account.setSpotifyUserId(profile.id());
        account.setDisplayName(profile.displayName());
        account.setProduct(profile.product());
        account.setRefreshTokenEncrypted(cipher.encrypt(tokens.refreshToken()));
        account.setConnectedAt(clock.instant());
        accountRepository.save(account);

        cache(user.getId(), tokens);
    }

    /** A current access token for the user's browser. Reused until shortly before it expires. */
    @Transactional
    public AccessToken accessToken(User user) {
        requireConfigured();
        Instant now = clock.instant();

        CachedToken cached = accessTokens.get(user.getId());
        if (cached != null && cached.expiresAt().isAfter(now.plus(EXPIRY_MARGIN))) {
            return new AccessToken(cached.accessToken(), Duration.between(now, cached.expiresAt()).toSeconds());
        }

        SpotifyAccount account = accountRepository.findByUser(user)
                .orElseThrow(() -> new BadRequestException("Connect your Spotify account first"));

        Tokens tokens;
        try {
            tokens = client.refresh(cipher.decrypt(account.getRefreshTokenEncrypted()));
        } catch (SpotifyException e) {
            if (e.isConnectionRevoked()) {
                forget(user);
                throw new BadRequestException(e.getMessage());
            }
            throw new FeatureUnavailableException(e.getMessage());
        } catch (IllegalArgumentException e) {
            // The encryption key changed since this account was connected.
            forget(user);
            throw new BadRequestException("Your Spotify connection needs to be set up again. Please reconnect");
        }

        if (tokens.refreshToken() != null) {
            // Spotify sometimes rotates the refresh token; the old one stops working when it does.
            account.setRefreshTokenEncrypted(cipher.encrypt(tokens.refreshToken()));
            accountRepository.save(account);
        }
        CachedToken fresh = cache(user.getId(), tokens);
        return new AccessToken(fresh.accessToken(), Duration.between(now, fresh.expiresAt()).toSeconds());
    }

    @Transactional
    public void disconnect(User user) {
        forget(user);
    }

    private void forget(User user) {
        accessTokens.remove(user.getId());
        accountRepository.deleteByUser(user);
    }

    private CachedToken cache(Long userId, Tokens tokens) {
        CachedToken cached = new CachedToken(tokens.accessToken(), clock.instant().plusSeconds(tokens.expiresInSeconds()));
        accessTokens.put(userId, cached);
        return cached;
    }

    private void requireConfigured() {
        if (!client.isConfigured()) {
            throw new FeatureUnavailableException("Spotify is not configured on this server");
        }
    }
}
