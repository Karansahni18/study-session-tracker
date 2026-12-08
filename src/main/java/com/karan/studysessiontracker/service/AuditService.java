package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.AuditLog;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.AuditLogRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Writes the security audit trail. Entries are saved in their own transaction so they survive a rollback of the action that failed. */
@Service
public class AuditService {

    public static final String REGISTER = "REGISTER";
    public static final String LOGIN = "LOGIN";
    public static final String LOGIN_FAILED = "LOGIN_FAILED";
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";
    public static final String LOGOUT = "LOGOUT";
    public static final String LOGOUT_ALL = "LOGOUT_ALL";
    public static final String REFRESH_TOKEN_REUSE = "REFRESH_TOKEN_REUSE";
    public static final String PASSWORD_CHANGED = "PASSWORD_CHANGED";
    public static final String PASSWORD_RESET = "PASSWORD_RESET";
    public static final String EMAIL_CHANGED = "EMAIL_CHANGED";
    public static final String EMAIL_VERIFIED = "EMAIL_VERIFIED";
    public static final String SOCIAL_LINKED = "SOCIAL_LINKED";
    public static final String ROLE_CHANGED = "ROLE_CHANGED";
    public static final String USER_SUSPENDED = "USER_SUSPENDED";
    public static final String USER_REACTIVATED = "USER_REACTIVATED";
    public static final String USER_DELETED = "USER_DELETED";
    public static final String SUPER_ADMIN_GRANTED = "SUPER_ADMIN_GRANTED";

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(String action, User actor, Long targetUserId, String detail, ClientInfo client) {
        AuditLog entry = new AuditLog();
        entry.setAction(action);
        if (actor != null) {
            entry.setActorUserId(actor.getId());
            entry.setActorName(actor.getUsername());
        }
        entry.setTargetUserId(targetUserId);
        entry.setDetail(detail == null || detail.length() <= 500 ? detail : detail.substring(0, 500));
        entry.setIpAddress(client == null ? null : client.ipAddress());
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLog> list(Pageable pageable) {
        return auditLogRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
    }
}
