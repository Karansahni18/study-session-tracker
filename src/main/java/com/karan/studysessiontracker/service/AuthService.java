package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.LoginRequest;
import com.karan.studysessiontracker.dto.request.RegisterRequest;
import com.karan.studysessiontracker.dto.response.AuthResponse;
import com.karan.studysessiontracker.dto.response.UserResponse;
import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.DuplicateResourceException;
import com.karan.studysessiontracker.exception.InvalidTokenException;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.AppUserPrincipal;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.JwtUtil;
import com.karan.studysessiontracker.security.PasswordPolicy;
import io.jsonwebtoken.JwtException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class AuthService {

    /**
     * What a sign-in step produces: the JSON body, plus the refresh token that goes into the cookie.
     * The refresh token is null when the body is only a two-factor challenge.
     */
    public record Tokens(AuthResponse response, String refreshToken) {
    }

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final AuthenticationManager authenticationManager;
    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;
    private final LoginAttemptService loginAttemptService;
    private final VerificationService verificationService;
    private final TwoFactorService twoFactorService;
    private final AuditService auditService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       PasswordPolicy passwordPolicy,
                       AuthenticationManager authenticationManager,
                       JwtUtil jwtUtil,
                       RefreshTokenService refreshTokenService,
                       LoginAttemptService loginAttemptService,
                       VerificationService verificationService,
                       TwoFactorService twoFactorService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.authenticationManager = authenticationManager;
        this.jwtUtil = jwtUtil;
        this.refreshTokenService = refreshTokenService;
        this.loginAttemptService = loginAttemptService;
        this.verificationService = verificationService;
        this.twoFactorService = twoFactorService;
        this.auditService = auditService;
    }

    public Tokens register(RegisterRequest request, ClientInfo client) {

        String username = request.getUsername().trim();
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateResourceException("Username is already taken");
        }
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }
        passwordPolicy.validate(request.getPassword(), username, email);

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setDisplayName(blankToNull(request.getDisplayName()));
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRole(Role.USER);

        try {
            user = userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // Two sign-ups with the same name or email at the same moment: the database constraint decides.
            throw new DuplicateResourceException("Username or email is already in use");
        }

        auditService.record(AuditService.REGISTER, user, user.getId(), null, client);
        verificationService.sendEmailVerification(user);

        return issueTokens(user, client);
    }

    public Tokens login(LoginRequest request, ClientInfo client) {

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.getUsername().trim(), request.getPassword()));
        } catch (BadCredentialsException e) {
            loginAttemptService.recordFailure(request.getUsername(), client);
            throw e;
        }

        AppUserPrincipal principal = (AppUserPrincipal) authentication.getPrincipal();
        return afterFirstFactor(principal.getUser(), client);
    }

    /**
     * Called once a password or an SMS code has been accepted. Accounts with two-factor sign-in get a
     * short-lived challenge instead of tokens, and must finish with {@link #completeTwoFactor}.
     */
    public Tokens afterFirstFactor(User user, ClientInfo client) {
        if (user.isTotpEnabled()) {
            return new Tokens(AuthResponse.challenge(user.getUsername(), jwtUtil.generateChallengeToken(user)), null);
        }
        return issueTokens(loginAttemptService.recordSuccess(user.getId(), client), client);
    }

    /** The second step for accounts with two-factor sign-in: an authenticator code or a recovery code. */
    public Tokens completeTwoFactor(String challenge, String code, ClientInfo client) {
        Long userId;
        try {
            userId = jwtUtil.parseChallenge(challenge);
        } catch (JwtException | IllegalArgumentException e) {
            throw new InvalidTokenException("That sign-in took too long. Please start again");
        }
        User user = userRepository.findById(userId)
                .filter(found -> found.getStatus() == AccountStatus.ACTIVE)
                .orElseThrow(() -> new InvalidTokenException("That sign-in took too long. Please start again"));

        if (user.isLockedNow()) {
            throw new LockedException("Account is locked");
        }
        if (!twoFactorService.verify(user, code)) {
            // Wrong codes count like wrong passwords, so the second factor cannot be guessed at leisure.
            loginAttemptService.recordFailure(user.getUsername(), client);
            throw new InvalidTokenException("That code is not correct");
        }
        return issueTokens(loginAttemptService.recordSuccess(user.getId(), client), client);
    }

    /** Exchanges the refresh cookie for a new access token and a new refresh token. */
    public Tokens refresh(String rawRefreshToken, ClientInfo client) {
        return toTokens(refreshTokenService.rotate(rawRefreshToken, client));
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    /** Starts a new session for a user who has already proved who they are (password, social sign-in). */
    public Tokens issueTokens(User user, ClientInfo client) {
        return toTokens(refreshTokenService.issue(user, client));
    }

    private Tokens toTokens(RefreshTokenService.Issued issued) {
        User user = issued.user();
        AuthResponse response = new AuthResponse(
                jwtUtil.generateAccessToken(user, issued.sessionId()),
                user.getUsername(),
                jwtUtil.accessTokenLifetimeSeconds(),
                UserResponse.from(user),
                false,
                null);
        return new Tokens(response, issued.rawToken());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
