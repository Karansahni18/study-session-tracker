package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.OtpCode;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.DuplicateResourceException;
import com.karan.studysessiontracker.exception.FeatureUnavailableException;
import com.karan.studysessiontracker.exception.InvalidTokenException;
import com.karan.studysessiontracker.exception.RateLimitedException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.integration.twilio.TwilioClient;
import com.karan.studysessiontracker.integration.twilio.TwilioClient.TwilioException;
import com.karan.studysessiontracker.repository.OtpCodeRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.TokenHasher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/**
 * Six-digit codes sent by SMS: to prove a phone number belongs to the user (needed before any
 * reminder is sent to it, so nobody can aim messages at a stranger's phone), and to sign in.
 * <p>
 * A code lasts ten minutes, dies after five wrong guesses, and at most three are sent to one
 * number per hour. With a million possibilities and five guesses, guessing is not practical.
 */
@Service
public class PhoneService {

    static final Duration CODE_LIFETIME = Duration.ofMinutes(10);
    static final int MAX_ATTEMPTS = 5;
    static final int MAX_CODES_PER_HOUR = 3;

    private static final String INVALID = "That code is not correct or has expired";

    private final OtpCodeRepository otpRepository;
    private final UserRepository userRepository;
    private final TwilioClient twilio;
    private final SecureRandom random = new SecureRandom();

    public PhoneService(OtpCodeRepository otpRepository, UserRepository userRepository, TwilioClient twilio) {
        this.otpRepository = otpRepository;
        this.userRepository = userRepository;
        this.twilio = twilio;
    }

    public boolean isAvailable() {
        return twilio.canSendSms();
    }

    /** Saves the number as unverified and texts a code to it. */
    @Transactional
    public void startVerification(User current, String phone) {
        requireAvailable();
        User user = reload(current);
        if (userRepository.existsByPhoneAndPhoneVerifiedTrueAndIdNot(phone, user.getId())) {
            throw new DuplicateResourceException("That phone number is already used by another account");
        }
        user.setPhone(phone);
        user.setPhoneVerified(false);
        userRepository.save(user);
        sendCode(user, phone, OtpCode.PHONE_VERIFY, "is your Study Session Tracker code to confirm this phone number.");
    }

    @Transactional(noRollbackFor = InvalidTokenException.class)
    public User confirmVerification(User current, String code) {
        User user = reload(current);
        if (user.getPhone() == null) {
            throw new BadRequestException("Add a phone number first");
        }
        consume(user.getPhone(), OtpCode.PHONE_VERIFY, code)
                .filter(owner -> owner.getId().equals(user.getId()))
                .orElseThrow(() -> new InvalidTokenException(INVALID));

        if (userRepository.existsByPhoneAndPhoneVerifiedTrueAndIdNot(user.getPhone(), user.getId())) {
            throw new DuplicateResourceException("That phone number is already used by another account");
        }
        user.setPhoneVerified(true);
        return userRepository.save(user);
    }

    /**
     * Texts a sign-in code if an account has verified this number. Says nothing either way,
     * so it cannot be used to find out which numbers have accounts.
     */
    @Transactional
    public void requestLoginCode(String phone) {
        requireAvailable();
        userRepository.findFirstByPhoneAndPhoneVerifiedTrue(phone).ifPresent(user -> {
            try {
                sendCode(user, phone, OtpCode.LOGIN, "is your Study Session Tracker sign-in code. Do not share it.");
            } catch (RateLimitedException | FeatureUnavailableException e) {
                // Swallowed on purpose: a different answer here would reveal that the number is registered.
            }
        });
    }

    /** @return the user who signed in with a correct code */
    @Transactional(noRollbackFor = InvalidTokenException.class)
    public User verifyLoginCode(String phone, String code) {
        return consume(phone, OtpCode.LOGIN, code)
                .filter(user -> user.isPhoneVerified() && phone.equals(user.getPhone()))
                .orElseThrow(() -> new InvalidTokenException(INVALID));
    }

    @Scheduled(cron = "0 15 4 * * *")
    @Transactional
    public void deleteOldCodes() {
        otpRepository.deleteExpiredBefore(Instant.now().minus(Duration.ofDays(1)));
    }

    private void sendCode(User user, String phone, String purpose, String messageSuffix) {
        if (otpRepository.countByPhoneAndCreatedAtAfter(phone, Instant.now().minus(Duration.ofHours(1))) >= MAX_CODES_PER_HOUR) {
            throw new RateLimitedException("Too many codes were sent to this number. Try again in an hour");
        }
        String code = String.format("%06d", random.nextInt(1_000_000));

        OtpCode otp = new OtpCode();
        otp.setUser(user);
        otp.setPhone(phone);
        otp.setPurpose(purpose);
        otp.setCodeHash(hash(phone, code));
        otp.setExpiresAt(Instant.now().plus(CODE_LIFETIME));
        otpRepository.save(otp);

        try {
            twilio.sendSms(phone, code + " " + messageSuffix);
        } catch (TwilioException e) {
            throw new FeatureUnavailableException(e.getMessage());
        }
    }

    /** Checks the newest unused code for this number and purpose; a correct code is used up, a wrong one counts against it. */
    private Optional<User> consume(String phone, String purpose, String code) {
        Optional<OtpCode> latest = otpRepository.findFirstByPhoneAndPurposeAndUsedAtIsNullOrderByCreatedAtDescIdDesc(phone, purpose);
        if (latest.isEmpty()) {
            return Optional.empty();
        }
        OtpCode otp = latest.get();
        if (otp.getExpiresAt().isBefore(Instant.now()) || otp.getAttempts() >= MAX_ATTEMPTS) {
            return Optional.empty();
        }
        if (code == null || !otp.getCodeHash().equals(hash(phone, code.trim()))) {
            otp.setAttempts(otp.getAttempts() + 1);
            return Optional.empty();
        }
        otp.setUsedAt(Instant.now());
        return Optional.of(otp.getUser());
    }

    /** The number is mixed in so the same six digits do not hash alike for different phones. */
    private static String hash(String phone, String code) {
        return TokenHasher.sha256Hex(phone + ":" + code);
    }

    private void requireAvailable() {
        if (!isAvailable()) {
            throw new FeatureUnavailableException("Text messages are not set up on this server");
        }
    }

    private User reload(User current) {
        return userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
