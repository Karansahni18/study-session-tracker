package com.karan.studysessiontracker.dto.response;

public record AdminStatsResponse(
        long totalUsers,
        long admins,
        long suspendedUsers,
        long signUpsLast7Days,
        long totalSubjects,
        long totalStudySessions) {
}
