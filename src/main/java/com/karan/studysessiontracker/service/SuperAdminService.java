package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/**
 * Grants SUPER_ADMIN to the account whose email equals SUPER_ADMIN_EMAIL.
 * The email must be verified first (by the emailed link or by Google/GitHub), so nobody can
 * claim the role just by registering with the owner's address.
 * Checked at startup and whenever an email becomes verified.
 */
@Service
public class SuperAdminService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminService.class);

    private final UserRepository userRepository;
    private final AuditService auditService;
    private final String superAdminEmail;

    public SuperAdminService(UserRepository userRepository, AuditService auditService, AppProperties properties) {
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.superAdminEmail = properties.superAdminEmail().trim().toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (superAdminEmail.isBlank()) {
            if (userRepository.countByRole(Role.SUPER_ADMIN) == 0) {
                log.warn("No super admin exists and SUPER_ADMIN_EMAIL is not set. Set it to the owner's email address.");
            }
            return;
        }
        userRepository.findByEmail(superAdminEmail).ifPresentOrElse(
                user -> {
                    if (!promoteIfOwner(user) && user.getRole() != Role.SUPER_ADMIN) {
                        log.warn("The account for SUPER_ADMIN_EMAIL exists but its email is not verified yet.");
                    }
                },
                () -> log.warn("No account uses SUPER_ADMIN_EMAIL yet. Register with that address and verify it to become super admin."));
    }

    /** @return true if the user was promoted by this call */
    @Transactional
    public boolean promoteIfOwner(User user) {
        if (superAdminEmail.isBlank()
                || user.getEmail() == null
                || !user.isEmailVerified()
                || user.getRole() == Role.SUPER_ADMIN
                || !superAdminEmail.equals(user.getEmail().toLowerCase(Locale.ROOT))) {
            return false;
        }
        user.setRole(Role.SUPER_ADMIN);
        userRepository.save(user);
        auditService.record(AuditService.SUPER_ADMIN_GRANTED, null, user.getId(),
                "Granted to the verified owner of SUPER_ADMIN_EMAIL", null);
        log.info("User '{}' is now SUPER_ADMIN.", user.getUsername());
        return true;
    }
}
