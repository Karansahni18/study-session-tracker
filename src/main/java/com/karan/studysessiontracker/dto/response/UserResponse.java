package com.karan.studysessiontracker.dto.response;

import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;

import java.time.Instant;

/** The logged-in user's own profile. */
public record UserResponse(
        Long id,
        String username,
        String email,
        boolean emailVerified,
        String displayName,
        Role role,
        UserType userType,
        String timezone,
        boolean onboarded,
        boolean hasPassword,
        Instant createdAt,
        Integer dailyGoalMinutes,
        Integer weeklyGoalMinutes,
        String phone,
        boolean phoneVerified,
        boolean twoFactorEnabled) {

    public static UserResponse from(User user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isEmailVerified(),
                user.getDisplayName(),
                user.getRole(),
                user.getUserType(),
                user.getTimezone(),
                user.isOnboarded(),
                user.getPassword() != null,
                user.getCreatedAt(),
                user.getDailyGoalMinutes(),
                user.getWeeklyGoalMinutes(),
                user.getPhone(),
                user.isPhoneVerified(),
                user.isTotpEnabled());
    }
}
