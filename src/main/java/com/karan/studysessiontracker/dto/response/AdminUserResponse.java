package com.karan.studysessiontracker.dto.response;

import com.karan.studysessiontracker.entity.AccountStatus;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;
import com.karan.studysessiontracker.security.UserManagementPolicy;

import java.time.Instant;

/** An account as shown in the admin area: account fields only, never the user's study content. */
public record AdminUserResponse(
        Long id,
        String username,
        String email,
        boolean emailVerified,
        String displayName,
        Role role,
        UserType userType,
        AccountStatus status,
        Instant createdAt,
        Instant lastLoginAt,
        boolean manageable) {

    /** @param viewer the admin looking at the list; decides whether action buttons apply to this row */
    public static AdminUserResponse from(User user, User viewer) {
        return new AdminUserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isEmailVerified(),
                user.getDisplayName(),
                user.getRole(),
                user.getUserType(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getLastLoginAt(),
                UserManagementPolicy.canManage(viewer, user));
    }
}
