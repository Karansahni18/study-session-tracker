package com.karan.studysessiontracker.dto.response;

import java.time.LocalDate;
import java.util.List;

/**
 * Numbers for the dashboard.
 *
 * @param daily     minutes studied per day for the last 84 days (12 weeks), oldest first, days without study included
 * @param bySubject minutes per subject over the last 30 days, largest first
 */
public record StatsResponse(
        int minutesToday,
        int minutesThisWeek,
        long totalMinutes,
        long totalSessions,
        int studyStreakDays,
        List<DayTotal> daily,
        List<SubjectTotal> bySubject) {

    public record DayTotal(LocalDate date, int minutes) {
    }

    public record SubjectTotal(String subject, int minutes) {
    }
}
