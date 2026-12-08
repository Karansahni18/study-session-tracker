package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.VerificationToken;
import com.karan.studysessiontracker.entity.VerificationToken.Purpose;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.InvalidTokenException;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.repository.VerificationTokenRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.PasswordPolicy;
import com.karan.studysessiontracker.security.TokenHasher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;

/** Email verification and password reset: both work by emailing a single-use link that expires. */
@Service
public class VerificationService {

    static final Duration EMAIL_VERIFY_LIFETIME = Duration.ofHours(24);
    static final Duration PASSWORD_RESET_LIFETIME = Duration.ofMinutes(30);

    private final VerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final RefreshTokenService refreshTokenService;
    private final SuperAdminService superAdminService;
    private final AuditService auditService;
    private final String frontendUrl;

    public VerificationService(VerificationTokenRepository tokenRepository,
                               UserRepository userRepository,
                               EmailService emailService,
                               PasswordEncoder passwordEncoder,
                               PasswordPolicy passwordPolicy,
                               RefreshTokenService refreshTokenService,
                               SuperAdminService superAdminService,
                               AuditService auditService,
                               AppProperties properties) {
        this.tokenRepository = tokenRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.refreshTokenService = refreshTokenService;
        this.superAdminService = superAdminService;
        this.auditService = auditService;
        this.frontendUrl = properties.frontendUrl().replaceAll("/+$", "");
    }

    @Transactional
    public void sendEmailVerification(User user) {
        if (user.getEmail() == null) {
            throw new BadRequestException("Add an email address to your account first");
        }
        if (user.isEmailVerified()) {
            throw new BadRequestException("Your email address is already verified");
        }
        String raw = createToken(user, Purpose.EMAIL_VERIFY, EMAIL_VERIFY_LIFETIME);
        emailService.send(user.getEmail(),
                "Confirm your email address",
                "Confirm your email address",
                "Hi " + nameOf(user) + ", please confirm that this is your email address. The link works for 24 hours.",
                "Confirm email",
                frontendUrl + "/verify-email?token=" + raw);
    }

    @Transactional
    public User verifyEmail(String rawToken, ClientInfo client) {
        VerificationToken token = consume(rawToken, Purpose.EMAIL_VERIFY);
        User user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);
        auditService.record(AuditService.EMAIL_VERIFIED, user, user.getId(), null, client);
        superAdminService.promoteIfOwner(user);
        return user;
    }

    /** Always succeeds from the caller's point of view, so it cannot be used to find out which emails have accounts. */
    @Transactional
    public void sendPasswordReset(String email) {
        userRepository.findByEmail(email.trim().toLowerCase(Locale.ROOT)).ifPresent(user -> {
            String raw = createToken(user, Purpose.PASSWORD_RESET, PASSWORD_RESET_LIFETIME);
            emailService.send(user.getEmail(),
                    "Reset your password",
                    "Reset your password",
                    "Hi " + nameOf(user) + ", someone asked to reset the password of your account. "
                            + "The link works for 30 minutes. If it was not you, ignore this message.",
                    "Choose a new password",
                    frontendUrl + "/reset-password?token=" + raw);
        });
    }

    @Transactional
    public void resetPassword(String rawToken, String newPassword, ClientInfo client) {
        VerificationToken token = consume(rawToken, Purpose.PASSWORD_RESET);
        User user = token.getUser();

        passwordPolicy.validate(newPassword, user.getUsername(), user.getEmail());

        user.setPassword(passwordEncoder.encode(newPassword));
        // Opening the emailed link proves control of the mailbox.
        user.setEmailVerified(true);
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.bumpTokenVersion();
        userRepository.save(user);

        refreshTokenService.revokeAll(user);
        auditService.record(AuditService.PASSWORD_RESET, user, user.getId(), null, client);
        superAdminService.promoteIfOwner(user);
    }

    @Scheduled(cron = "0 45 3 * * *")
    @Transactional
    public void deleteLongExpired() {
        tokenRepository.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(7)));
    }

    private String createToken(User user, Purpose purpose, Duration lifetime) {
        tokenRepository.invalidateOpenTokens(user, purpose, Instant.now());

        String raw = TokenHasher.newToken();
        VerificationToken token = new VerificationToken();
        token.setUser(user);
        token.setPurpose(purpose);
        token.setTokenHash(TokenHasher.sha256Hex(raw));
        token.setExpiresAt(Instant.now().plus(lifetime));
        tokenRepository.save(token);
        return raw;
    }

    private VerificationToken consume(String rawToken, Purpose purpose) {
        VerificationToken token = tokenRepository.findByTokenHashWithUser(TokenHasher.sha256Hex(rawToken))
                .filter(t -> t.getPurpose() == purpose)
                .filter(VerificationToken::isUsable)
                .orElseThrow(() -> new InvalidTokenException("This link is invalid or has expired. Request a new one"));
        token.setUsedAt(Instant.now());
        return token;
    }

    private static String nameOf(User user) {
        return user.getDisplayName() != null && !user.getDisplayName().isBlank()
                ? user.getDisplayName() : user.getUsername();
    }
}
