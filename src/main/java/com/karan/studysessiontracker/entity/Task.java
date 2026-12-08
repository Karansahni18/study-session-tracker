package com.karan.studysessiontracker.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

/**
 * One line of the user's checklist.
 * <p>
 * With {@code autoReset} on, the task is a habit: it is "done" only for the day it was ticked,
 * and is unticked again at the user's next midnight on the days it repeats.
 * With it off, the task is a one-off: once ticked it stays done.
 */
@Entity
@Table(name = "task", indexes = @Index(name = "idx_task_user", columnList = "user_id, sort_order"))
@Getter
@Setter
@NoArgsConstructor
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_id")
    @OnDelete(action = OnDeleteAction.SET_NULL)
    private Subject subject;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(length = 500)
    private String notes;

    @Column(name = "auto_reset", nullable = false)
    private boolean autoReset;

    /** ISO weekday numbers (1 = Monday) separated by commas, e.g. "1,2,3,4,5". Null means every day. Only used with autoReset. */
    @Column(name = "repeat_days", length = 20)
    private String repeatDays;

    /** Only for one-off tasks: the day it should be finished by. */
    @Column(name = "due_date")
    private LocalDate dueDate;

    /** Time of day, in the user's timezone, after which an unticked task triggers a reminder. */
    @Column(name = "due_time")
    private LocalTime dueTime;

    @Column(name = "reminder_enabled", nullable = false)
    private boolean reminderEnabled;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    public List<Integer> repeatDayNumbers() {
        if (repeatDays == null || repeatDays.isBlank()) {
            return List.of(1, 2, 3, 4, 5, 6, 7);
        }
        return Arrays.stream(repeatDays.split(",")).map(String::trim).map(Integer::valueOf).sorted().toList();
    }

    /** One-off tasks are always "on"; habits only on the weekdays they repeat. */
    public boolean isScheduledOn(LocalDate date) {
        if (!autoReset) {
            return true;
        }
        DayOfWeek day = date.getDayOfWeek();
        return repeatDayNumbers().contains(day.getValue());
    }
}
