package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * @param autoReset  true for a habit that unticks itself every day it repeats; false for a one-off task
 * @param repeatDays ISO weekday numbers (1 = Monday ... 7 = Sunday) the habit repeats on; empty or null means every day
 * @param dueDate    one-off tasks only
 * @param dueTime    time of day after which a reminder is sent if the task is still unticked
 */
public record TaskRequest(
        @NotBlank(message = "Title is required")
        @Size(max = 120, message = "Title must not exceed 120 characters") String title,
        @Size(max = 500, message = "Notes must not exceed 500 characters") String notes,
        Long subjectId,
        boolean autoReset,
        @Size(max = 7, message = "At most 7 days") List<@Min(1) @Max(7) Integer> repeatDays,
        LocalDate dueDate,
        LocalTime dueTime,
        boolean reminderEnabled) {
}
