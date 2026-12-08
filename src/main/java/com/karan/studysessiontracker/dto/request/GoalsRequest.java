package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Study targets in minutes. Send null to remove a goal. */
public record GoalsRequest(
        @Min(value = 5, message = "A daily goal must be at least 5 minutes")
        @Max(value = 1440, message = "A daily goal cannot exceed 24 hours") Integer dailyMinutes,
        @Min(value = 5, message = "A weekly goal must be at least 5 minutes")
        @Max(value = 10080, message = "A weekly goal cannot exceed 7 days") Integer weeklyMinutes) {
}
