package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.response.AdminStatsResponse;
import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.StudySessionRepository;
import com.karan.studysessiontracker.repository.SubjectRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.UserManagementPolicy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * User management for admins. Every method is guarded twice: by role here (@PreAuthorize),
 * and by {@link UserManagementPolicy} for who the target is.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AdminService {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudySessionRepository studySessionRepository;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    public AdminService(UserRepository userRepository,
                        SubjectRepository subjectRepository,
                        StudySessionRepository studySessionRepository,
                        RefreshTokenService refreshTokenService,
                        AuditService auditService) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.studySessionRepository = studySessionRepository;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public Page<User> listUsers(String query, Pageable pageable) {
        String q = query == null || query.isBlank() ? null : query.trim();
        return userRepository.search(q, pageable);
    }

    @Transactional(readOnly = true)
    public AdminStatsResponse stats() {
        return new AdminStatsResponse(
                userRepository.count(),
                userRepository.countByRole(Role.ADMIN) + userRepository.countByRole(Role.SUPER_ADMIN),
                userRepository.countByStatus(AccountStatus.SUSPENDED),
                userRepository.countByCreatedAtAfter(Instant.now().minus(Duration.ofDays(7))),
                subjectRepository.count(),
                studySessionRepository.count());
    }

    /** Suspending signs the user out everywhere at once; reactivating lets them sign in again. */
    @Transactional
    public User setStatus(User actor, Long targetId, AccountStatus status, ClientInfo client) {
        User target = find(targetId);
        UserManagementPolicy.requireCanManage(actor, target);

        if (target.getStatus() != status) {
            target.setStatus(status);
            if (status == AccountStatus.SUSPENDED) {
                target.bumpTokenVersion();
                refreshTokenService.revokeAll(target);
            }
            target = userRepository.save(target);
            auditService.record(
                    status == AccountStatus.SUSPENDED ? AuditService.USER_SUSPENDED : AuditService.USER_REACTIVATED,
                    actor, target.getId(), target.getUsername(), client);
        }
        return target;
    }

    @Transactional
    public void forceLogout(User actor, Long targetId, ClientInfo client) {
        User target = find(targetId);
        UserManagementPolicy.requireCanManage(actor, target);

        target.bumpTokenVersion();
        userRepository.save(target);
        refreshTokenService.revokeAll(target);
        auditService.record(AuditService.LOGOUT_ALL, actor, target.getId(), "Forced by an admin", client);
    }

    @Transactional
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public User setRole(User actor, Long targetId, Role newRole, ClientInfo client) {
        User target = find(targetId);
        UserManagementPolicy.requireCanAssignRole(actor, target, newRole);

        if (target.getRole() != newRole) {
            Role previous = target.getRole();
            target.setRole(newRole);
            target = userRepository.save(target);
            auditService.record(AuditService.ROLE_CHANGED, actor, target.getId(),
                    target.getUsername() + ": " + previous + " -> " + newRole, client);
        }
        return target;
    }

    /** Permanently removes the account and everything it owns. Audit entries are kept. */
    @Transactional
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public void deleteUser(User actor, Long targetId, ClientInfo client) {
        User target = find(targetId);
        UserManagementPolicy.requireCanManage(actor, target);

        studySessionRepository.deleteByUser(target);
        subjectRepository.deleteByUser(target);
        // Refresh tokens, emailed tokens and linked social accounts go with the row (ON DELETE CASCADE).
        userRepository.delete(target);

        auditService.record(AuditService.USER_DELETED, actor, targetId, target.getUsername(), client);
    }

    private User find(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }
}
