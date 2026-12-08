package com.karan.studysessiontracker.dto.response;

import com.karan.studysessiontracker.entity.AuditLog;

import java.time.Instant;

public record AuditLogResponse(
        Long id,
        String action,
        Long actorUserId,
        String actorName,
        Long targetUserId,
        String detail,
        String ipAddress,
        Instant createdAt) {

    public static AuditLogResponse from(AuditLog entry) {
        return new AuditLogResponse(entry.getId(), entry.getAction(), entry.getActorUserId(), entry.getActorName(),
                entry.getTargetUserId(), entry.getDetail(), entry.getIpAddress(), entry.getCreatedAt());
    }
}
