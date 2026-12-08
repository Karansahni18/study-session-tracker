package com.karan.studysessiontracker.security;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

/** Issues and reads the short-lived access token. */
@Component
public class JwtUtil {

    public static final String ISSUER = "studysessiontracker";
    public static final String CLAIM_TOKEN_VERSION = "ver";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_USERNAME = "usr";
    public static final String CLAIM_TYPE = "typ";
    public static final String TYPE_TWO_FACTOR = "2fa";
    static final Duration CHALLENGE_LIFETIME = Duration.ofMinutes(5);
    public static final String CLAIM_SESSION_ID = "sid";

    private final SecretKey signingKey;
    private final Duration accessTokenLifetime;

    public JwtUtil(@Value("${jwt.secret}") String secret, AppProperties properties) {
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT_SECRET must be at least 32 characters long");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.accessTokenLifetime = Duration.ofMinutes(properties.security().accessTokenMinutes());
    }

    /** @param sessionId the refresh-token family this access token belongs to; identifies the device */
    public String generateAccessToken(User user, String sessionId) {
        Date now = new Date();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_USERNAME, user.getUsername())
                .claim(CLAIM_ROLE, user.getRole().name())
                .claim(CLAIM_TOKEN_VERSION, user.getTokenVersion())
                .claim(CLAIM_SESSION_ID, sessionId)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTokenLifetime.toMillis()))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * A five-minute token that only says "this user's password was correct; a second factor is still owed".
     * It is not an access token: it has a type claim the request filter refuses, and no token version.
     */
    public String generateChallengeToken(User user) {
        Date now = new Date();
        return Jwts.builder()
                .issuer(ISSUER)
                .subject(String.valueOf(user.getId()))
                .claim(CLAIM_TYPE, TYPE_TWO_FACTOR)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + CHALLENGE_LIFETIME.toMillis()))
                .signWith(signingKey, Jwts.SIG.HS256)
                .compact();
    }

    /**
     * @return the user id a valid two-factor challenge was issued for
     * @throws io.jsonwebtoken.JwtException if the token is not a valid, unexpired challenge
     */
    public Long parseChallenge(String token) {
        Claims claims = parse(token);
        if (!TYPE_TWO_FACTOR.equals(claims.get(CLAIM_TYPE, String.class))) {
            throw new io.jsonwebtoken.JwtException("Not a two-factor challenge");
        }
        return Long.valueOf(claims.getSubject());
    }

    public long accessTokenLifetimeSeconds() {
        return accessTokenLifetime.toSeconds();
    }

    /**
     * Verifies signature, issuer and expiry.
     *
     * @throws io.jsonwebtoken.JwtException if the token is not valid
     */
    public Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
