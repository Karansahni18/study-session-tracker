package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.RefreshToken;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.InvalidTokenException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.RefreshTokenRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.TokenHasher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Refresh tokens are opaque random strings, stored only as hashes, and single-use:
 * every refresh replaces the token with a new one in the same "family" (one family per sign-in).
 * Presenting a token that was already replaced means it was copied, so the whole family is revoked.
 */
@Service
public class RefreshTokenService {

    /** Two tabs refreshing at the same moment is normal; inside this window a replayed token is refused but not treated as theft. */
    static final Duration REUSE_GRACE = Duration.ofSeconds(10);

    private static final String EXPIRED_MESSAGE = "Your session has expired. Please sign in again";

    /** A freshly issued token: the raw value goes to the browser cookie, the session id into the access token. */
    public record Issued(User user, String rawToken, String sessionId) {
    }

    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;
    private final Duration lifetime;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository,
                               AuditService auditService,
                               AppProperties properties) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
        this.lifetime = Duration.ofDays(properties.security().refreshTokenDays());
    }

    /** Starts a new session (a new token family) for a user who just signed in. */
    @Transactional
    public Issued issue(User user, ClientInfo client) {
        return create(user, UUID.randomUUID().toString(), client);
    }

    /** Exchanges a valid refresh token for a new one. */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public Issued rotate(String rawToken, ClientInfo client) {
        Instant now = Instant.now();

        RefreshToken current = refreshTokenRepository.findByTokenHashWithUser(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(() -> new InvalidTokenException(EXPIRED_MESSAGE));

        if (current.getRevokedAt() != null || !current.getExpiresAt().isAfter(now)) {
            throw new InvalidTokenException(EXPIRED_MESSAGE);
        }

        if (current.getReplacedAt() != null) {
            if (current.getReplacedAt().isBefore(now.minus(REUSE_GRACE))) {
                refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
                auditService.record(AuditService.REFRESH_TOKEN_REUSE, current.getUser(), current.getUser().getId(),
                        "An already-used refresh token was presented; the session was ended", client);
            }
            throw new InvalidTokenException(EXPIRED_MESSAGE);
        }

        User user = current.getUser();
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new InvalidTokenException("This account has been suspended");
        }

        current.setReplacedAt(now);
        return create(user, current.getFamilyId(), client);
    }

    /** Ends the session the given token belongs to. Unknown tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        refreshTokenRepository.findByTokenHashWithUser(TokenHasher.sha256Hex(rawToken))
                .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now()));
    }

    @Transactional
    public void revokeAll(User user) {
        refreshTokenRepository.revokeAllForUser(user, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<RefreshToken> activeSessions(User user) {
        return refreshTokenRepository.findActiveByUser(user, Instant.now());
    }

    /** Ends one of the user's own sessions, chosen from {@link #activeSessions}. */
    @Transactional
    public void revokeSession(User user, Long tokenId) {
        RefreshToken token = refreshTokenRepository.findById(tokenId)
                .filter(t -> t.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now());
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public void deleteLongExpired() {
        refreshTokenRepository.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(7)));
    }

    private Issued create(User user, String familyId, ClientInfo client) {
        String raw = TokenHasher.newToken();

        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenHash(TokenHasher.sha256Hex(raw));
        token.setFamilyId(familyId);
        token.setExpiresAt(Instant.now().plus(lifetime));
        if (client != null) {
            token.setUserAgent(client.userAgent());
            token.setIpAddress(client.ipAddress());
        }
        refreshTokenRepository.save(token);

        return new Issued(user, raw, familyId);
    }
}
