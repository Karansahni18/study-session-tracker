package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.RecoveryCode;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.RecoveryCodeRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.TokenCipher;
import com.karan.studysessiontracker.security.TokenHasher;
import com.karan.studysessiontracker.security.Totp;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Two-factor sign-in with an authenticator app. The shared secret is stored encrypted; recovery
 * codes are stored hashed and each works once.
 */
@Service
public class TwoFactorService {

    static final String ISSUER = "Study Session Tracker";
    static final int RECOVERY_CODES = 8;
    private static final String RECOVERY_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";

    /** What the set-up screen shows: the secret to type by hand, and the same thing as a QR-code address. */
    public record Setup(String secret, String otpauthUri) {
    }

    public record Status(boolean enabled, long recoveryCodesLeft) {
    }

    private final UserRepository userRepository;
    private final RecoveryCodeRepository recoveryCodeRepository;
    private final TokenCipher cipher;
    private final AuditService auditService;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public TwoFactorService(UserRepository userRepository, RecoveryCodeRepository recoveryCodeRepository,
                            TokenCipher cipher, AuditService auditService, Clock clock) {
        this.userRepository = userRepository;
        this.recoveryCodeRepository = recoveryCodeRepository;
        this.cipher = cipher;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Status status(User user) {
        return new Status(user.isTotpEnabled(), user.isTotpEnabled() ? recoveryCodeRepository.countByUserAndUsedAtIsNull(user) : 0);
    }

    /** Step 1: creates a secret. Nothing is enforced until {@link #enable} proves the app is showing the right codes. */
    @Transactional
    public Setup beginSetup(User current) {
        User user = reload(current);
        if (user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor sign-in is already on. Turn it off first to set it up again");
        }
        String secret = Totp.newSecret();
        user.setTotpSecretEncrypted(cipher.encrypt(secret));
        user.setTotpLastStep(null);
        userRepository.save(user);
        return new Setup(secret, Totp.otpauthUri(ISSUER, user.getEmail() != null ? user.getEmail() : user.getUsername(), secret));
    }

    /**
     * Step 2: turns two-factor on once a code from the app is confirmed.
     *
     * @return the recovery codes, shown to the user exactly once
     */
    @Transactional
    public List<String> enable(User current, String code, ClientInfo client) {
        User user = reload(current);
        if (user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor sign-in is already on");
        }
        if (user.getTotpSecretEncrypted() == null || !acceptTotp(user, code)) {
            throw new BadRequestException("That code is not correct. Check the time on your phone and try the next code");
        }
        user.setTotpEnabled(true);
        userRepository.save(user);

        recoveryCodeRepository.deleteByUser(user);
        List<String> codes = new ArrayList<>();
        for (int i = 0; i < RECOVERY_CODES; i++) {
            String recovery = newRecoveryCode();
            codes.add(recovery);
            recoveryCodeRepository.save(new RecoveryCode(user, TokenHasher.sha256Hex(normalise(recovery))));
        }
        auditService.record("TWO_FACTOR_ENABLED", user, user.getId(), null, client);
        return codes;
    }

    /** Turning it off needs a current code (or a recovery code), so a stolen session alone cannot do it. */
    @Transactional
    public void disable(User current, String code, ClientInfo client) {
        User user = reload(current);
        if (!user.isTotpEnabled()) {
            throw new BadRequestException("Two-factor sign-in is not on");
        }
        if (!verify(user, code)) {
            throw new BadRequestException("That code is not correct");
        }
        user.setTotpEnabled(false);
        user.setTotpSecretEncrypted(null);
        user.setTotpLastStep(null);
        userRepository.save(user);
        recoveryCodeRepository.deleteByUser(user);
        auditService.record("TWO_FACTOR_DISABLED", user, user.getId(), null, client);
    }

    /**
     * Checks a second factor at sign-in: a six-digit app code, or one of the recovery codes.
     * A code that is accepted is used up.
     */
    @Transactional
    public boolean verify(User user, String code) {
        if (code == null || !user.isTotpEnabled()) {
            return false;
        }
        String trimmed = code.trim();
        if (trimmed.matches("\\d{6}")) {
            return acceptTotp(user, trimmed);
        }
        return recoveryCodeRepository
                .findByUserAndCodeHashAndUsedAtIsNull(user, TokenHasher.sha256Hex(normalise(trimmed)))
                .map(recovery -> {
                    recovery.setUsedAt(Instant.now());
                    return true;
                })
                .orElse(false);
    }

    private boolean acceptTotp(User user, String code) {
        String secret;
        try {
            secret = cipher.decrypt(user.getTotpSecretEncrypted());
        } catch (IllegalArgumentException e) {
            return false;
        }
        long step = Totp.verify(secret, code == null ? null : code.trim(), clock.instant().getEpochSecond(), user.getTotpLastStep());
        if (step < 0) {
            return false;
        }
        user.setTotpLastStep(step);
        userRepository.save(user);
        return true;
    }

    /** Ten characters in two groups, e.g. "k7m2p-x9qfa", from letters and digits that are hard to confuse. */
    private String newRecoveryCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            if (i == 5) {
                code.append('-');
            }
            code.append(RECOVERY_ALPHABET.charAt(random.nextInt(RECOVERY_ALPHABET.length())));
        }
        return code.toString();
    }

    private static String normalise(String recoveryCode) {
        return recoveryCode.replace("-", "").replace(" ", "").toLowerCase(Locale.ROOT);
    }

    private User reload(User current) {
        return userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
