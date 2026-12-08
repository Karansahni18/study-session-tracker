package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.UpdateProfileRequest;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.DuplicateResourceException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.PasswordPolicy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Locale;

/** Changes a user makes to their own account. */
@Service
public class AccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordPolicy passwordPolicy;
    private final RefreshTokenService refreshTokenService;
    private final VerificationService verificationService;
    private final AuditService auditService;

    public AccountService(UserRepository userRepository,
                          PasswordEncoder passwordEncoder,
                          PasswordPolicy passwordPolicy,
                          RefreshTokenService refreshTokenService,
                          VerificationService verificationService,
                          AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordPolicy = passwordPolicy;
        this.refreshTokenService = refreshTokenService;
        this.verificationService = verificationService;
        this.auditService = auditService;
    }

    @Transactional
    public User updateProfile(User current, UpdateProfileRequest request) {
        User user = reload(current);

        if (request.displayName() != null) {
            user.setDisplayName(request.displayName().isBlank() ? null : request.displayName().trim());
        }
        if (request.timezone() != null) {
            try {
                user.setTimezone(ZoneId.of(request.timezone().trim()).getId());
            } catch (DateTimeException e) {
                throw new BadRequestException("Unknown timezone: " + request.timezone());
            }
        }
        if (request.userType() != null) {
            user.setUserType(request.userType());
        }
        return userRepository.save(user);
    }

    /** Sets or clears the study targets. A weekly goal smaller than the daily one would be met by a single day, so it is refused. */
    @Transactional
    public User setGoals(User current, Integer dailyMinutes, Integer weeklyMinutes) {
        if (dailyMinutes != null && weeklyMinutes != null && weeklyMinutes < dailyMinutes) {
            throw new BadRequestException("The weekly goal cannot be smaller than the daily goal");
        }
        User user = reload(current);
        user.setDailyGoalMinutes(dailyMinutes);
        user.setWeeklyGoalMinutes(weeklyMinutes);
        return userRepository.save(user);
    }

    /** Sets or replaces the email address. The new address starts unverified and a confirmation link is sent to it. */
    @Transactional
    public User setEmail(User current, String newEmail, String currentPassword, ClientInfo client) {
        User user = reload(current);
        String email = newEmail.trim().toLowerCase(Locale.ROOT);

        if (email.equals(user.getEmail())) {
            throw new BadRequestException("That is already your email address");
        }
        requireCurrentPassword(user, currentPassword);
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("An account with this email already exists");
        }

        user.setEmail(email);
        user.setEmailVerified(false);
        user = userRepository.save(user);

        auditService.record(AuditService.EMAIL_CHANGED, user, user.getId(), null, client);
        verificationService.sendEmailVerification(user);
        return user;
    }

    /** Changes the password and signs the user out everywhere; the caller then starts a fresh session for this device. */
    @Transactional
    public User changePassword(User current, String currentPassword, String newPassword, ClientInfo client) {
        User user = reload(current);

        requireCurrentPassword(user, currentPassword);
        passwordPolicy.validate(newPassword, user.getUsername(), user.getEmail());

        user.setPassword(passwordEncoder.encode(newPassword));
        user.bumpTokenVersion();
        user = userRepository.save(user);

        refreshTokenService.revokeAll(user);
        auditService.record(AuditService.PASSWORD_CHANGED, user, user.getId(), null, client);
        return user;
    }

    /** Ends every session of the user, on every device. */
    @Transactional
    public void logoutEverywhere(User current, ClientInfo client) {
        User user = reload(current);
        user.bumpTokenVersion();
        userRepository.save(user);
        refreshTokenService.revokeAll(user);
        auditService.record(AuditService.LOGOUT_ALL, user, user.getId(), null, client);
    }

    /** Accounts created through Google or GitHub have no password, so there is nothing to confirm. */
    private void requireCurrentPassword(User user, String currentPassword) {
        if (user.getPassword() == null) {
            return;
        }
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new BadRequestException("Current password is incorrect");
        }
    }

    private User reload(User current) {
        return userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
