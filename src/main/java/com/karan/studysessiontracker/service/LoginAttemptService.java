package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.UserDetailsServiceImpl;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/** Counts wrong passwords per account and locks the account for a while after too many in a row. */
@Service
public class LoginAttemptService {

    private final UserRepository userRepository;
    private final UserDetailsServiceImpl userLookup;
    private final AuditService auditService;
    private final int maxFailedLogins;
    private final Duration lockDuration;

    public LoginAttemptService(UserRepository userRepository,
                               UserDetailsServiceImpl userLookup,
                               AuditService auditService,
                               AppProperties properties) {
        this.userRepository = userRepository;
        this.userLookup = userLookup;
        this.auditService = auditService;
        this.maxFailedLogins = properties.security().maxFailedLogins();
        this.lockDuration = Duration.ofMinutes(properties.security().lockMinutes());
    }

    @Transactional
    public void recordFailure(String identifier, ClientInfo client) {
        userLookup.findByIdentifier(identifier).ifPresent(user -> {
            user.setFailedLoginCount(user.getFailedLoginCount() + 1);

            if (user.getFailedLoginCount() >= maxFailedLogins) {
                user.setLockedUntil(Instant.now().plus(lockDuration));
                user.setFailedLoginCount(0);
                auditService.record(AuditService.ACCOUNT_LOCKED, null, user.getId(),
                        "Locked for " + lockDuration.toMinutes() + " minutes after repeated wrong passwords", client);
            } else {
                auditService.record(AuditService.LOGIN_FAILED, null, user.getId(), "Wrong password", client);
            }
            userRepository.save(user);
        });
    }

    @Transactional
    public User recordSuccess(Long userId, ClientInfo client) {
        User user = userRepository.findById(userId).orElseThrow();
        user.setFailedLoginCount(0);
        user.setLockedUntil(null);
        user.setLastLoginAt(Instant.now());
        auditService.record(AuditService.LOGIN, user, user.getId(), null, client);
        return userRepository.save(user);
    }
}
