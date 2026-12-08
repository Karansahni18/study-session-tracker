package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.response.StatsResponse;
import com.karan.studysessiontracker.dto.response.StatsResponse.DayTotal;
import com.karan.studysessiontracker.dto.response.StatsResponse.SubjectTotal;
import com.karan.studysessiontracker.entity.StudySession;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.StudySessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Aggregates study sessions for the dashboard. */
@Service
public class StatsService {

    static final int HISTORY_DAYS = 84;
    static final int SUBJECT_WINDOW_DAYS = 30;

    private final StudySessionRepository sessionRepository;
    private final TaskService taskService;

    public StatsService(StudySessionRepository sessionRepository, TaskService taskService) {
        this.sessionRepository = sessionRepository;
        this.taskService = taskService;
    }

    @Transactional(readOnly = true)
    public StatsResponse summary(User user) {
        LocalDate today = taskService.nowFor(user).toLocalDate();
        LocalDate from = today.minusDays(HISTORY_DAYS - 1);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate subjectFrom = today.minusDays(SUBJECT_WINDOW_DAYS - 1);

        Map<LocalDate, Integer> perDay = new HashMap<>();
        Map<String, Integer> perSubject = new HashMap<>();

        for (StudySession session : sessionRepository.findByUserAndSessionDateGreaterThanEqual(user, from)) {
            perDay.merge(session.getSessionDate(), session.getDurationMinutes(), Integer::sum);
            if (!session.getSessionDate().isBefore(subjectFrom)) {
                perSubject.merge(session.getSubject().getName(), session.getDurationMinutes(), Integer::sum);
            }
        }

        List<DayTotal> daily = new ArrayList<>(HISTORY_DAYS);
        int minutesThisWeek = 0;
        for (LocalDate day = from; !day.isAfter(today); day = day.plusDays(1)) {
            int minutes = perDay.getOrDefault(day, 0);
            daily.add(new DayTotal(day, minutes));
            if (!day.isBefore(weekStart)) {
                minutesThisWeek += minutes;
            }
        }

        // A streak survives until the end of today even if nothing is logged yet.
        int streak = 0;
        for (LocalDate day = perDay.containsKey(today) ? today : today.minusDays(1);
             perDay.containsKey(day); day = day.minusDays(1)) {
            streak++;
        }

        List<SubjectTotal> bySubject = perSubject.entrySet().stream()
                .map(entry -> new SubjectTotal(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparingInt(SubjectTotal::minutes).reversed())
                .toList();

        return new StatsResponse(
                perDay.getOrDefault(today, 0),
                minutesThisWeek,
                sessionRepository.totalMinutes(user),
                sessionRepository.countByUser(user),
                streak,
                daily,
                bySubject,
                user.getDailyGoalMinutes(),
                user.getWeeklyGoalMinutes());
    }
}
