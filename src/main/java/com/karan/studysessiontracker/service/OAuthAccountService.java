package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserIdentity;
import com.karan.studysessiontracker.exception.OAuthLoginException;
import com.karan.studysessiontracker.repository.UserIdentityRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/** Decides which account a Google or GitHub sign-in belongs to, creating or linking one when needed. */
@Service
public class OAuthAccountService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final RefreshTokenService refreshTokenService;
    private final SuperAdminService superAdminService;
    private final AuditService auditService;

    public OAuthAccountService(UserRepository userRepository,
                               UserIdentityRepository identityRepository,
                               RefreshTokenService refreshTokenService,
                               SuperAdminService superAdminService,
                               AuditService auditService) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
        this.refreshTokenService = refreshTokenService;
        this.superAdminService = superAdminService;
        this.auditService = auditService;
    }

    /**
     * @param provider       "google" or "github"
     * @param providerUserId the provider's stable id for the person
     * @param verifiedEmail  an address the provider has verified, or null if it has none
     */
    @Transactional
    public User resolve(String provider, String providerUserId, String verifiedEmail, String displayName,
                        ClientInfo client) {

        Optional<UserIdentity> known = identityRepository.findByProviderSubject(provider, providerUserId);
        User user;

        if (known.isPresent()) {
            user = known.get().getUser();
        } else {
            if (verifiedEmail == null || verifiedEmail.isBlank()) {
                throw new OAuthLoginException("email_unavailable",
                        "The " + provider + " account has no verified email address");
            }
            String email = verifiedEmail.trim().toLowerCase(Locale.ROOT);
            user = userRepository.findByEmail(email)
                    .map(this::claimForVerifiedOwner)
                    .orElseGet(() -> createUser(email, displayName));
            link(user, provider, providerUserId, email);
            auditService.record(AuditService.SOCIAL_LINKED, user, user.getId(), provider, client);
        }

        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw new OAuthLoginException("account_suspended", "This account has been suspended");
        }

        user.setLastLoginAt(Instant.now());
        user = userRepository.save(user);
        auditService.record(AuditService.LOGIN, user, user.getId(), "via " + provider, client);
        superAdminService.promoteIfOwner(user);
        return user;
    }

    /**
     * An existing account already uses this email. If that account never confirmed the address,
     * it may have been created by someone else to lie in wait, so its password and sessions are
     * discarded before the real owner of the mailbox is let in.
     */
    private User claimForVerifiedOwner(User existing) {
        if (!existing.isEmailVerified()) {
            existing.setPassword(null);
            existing.setEmailVerified(true);
            existing.bumpTokenVersion();
            refreshTokenService.revokeAll(existing);
        }
        return existing;
    }

    private User createUser(String email, String displayName) {
        User user = new User();
        user.setUsername(uniqueUsername(email));
        user.setEmail(email);
        user.setEmailVerified(true);
        user.setDisplayName(displayName == null || displayName.isBlank() ? null
                : displayName.trim().substring(0, Math.min(60, displayName.trim().length())));
        user.setRole(Role.USER);
        return userRepository.save(user);
    }

    private void link(User user, String provider, String providerUserId, String email) {
        UserIdentity identity = new UserIdentity();
        identity.setUser(user);
        identity.setProvider(provider);
        identity.setProviderUserId(providerUserId);
        identity.setEmail(email);
        identityRepository.save(identity);
    }

    private String uniqueUsername(String email) {
        String base = email.split("@")[0].replaceAll("[^A-Za-z0-9_.-]", "");
        if (base.length() < 3) {
            base = "user" + base;
        }
        base = base.substring(0, Math.min(14, base.length()));

        String candidate = base;
        while (userRepository.existsByUsername(candidate)) {
            candidate = base + (1000 + RANDOM.nextInt(9000));
        }
        return candidate;
    }
}
