package com.karan.studysessiontracker.dto.response;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * @param done           habits: ticked today; one-off tasks: ticked at any time
 * @param scheduledToday habits only appear as "due" on the weekdays they repeat
 * @param overdue        not done and past its due time (or due date)
 * @param streak         habits: how many scheduled days in a row it has been ticked
 */
public record TaskResponse(
        Long id,
        String title,
        String notes,
        Long subjectId,
        String subjectName,
        boolean autoReset,
        List<Integer> repeatDays,
        LocalDate dueDate,
        LocalTime dueTime,
        boolean reminderEnabled,
        boolean done,
        boolean scheduledToday,
        boolean overdue,
        int streak) {
}
