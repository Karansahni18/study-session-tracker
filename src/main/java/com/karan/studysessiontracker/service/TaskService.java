package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.request.TaskRequest;
import com.karan.studysessiontracker.dto.response.TaskResponse;
import com.karan.studysessiontracker.entity.Task;
import com.karan.studysessiontracker.entity.TaskCompletion;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.repository.TaskCompletionRepository;
import com.karan.studysessiontracker.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The checklist. "Done" is never stored on the task itself: a task is done for a day if a
 * completion row exists for that day. That is what makes auto-reset work without any nightly
 * job: at the user's midnight "today" simply becomes a day with no completion yet.
 */
@Service
public class TaskService {

    static final int MAX_TASKS_PER_USER = 200;
    private static final int STREAK_LOOKBACK_DAYS = 120;

    private final TaskRepository taskRepository;
    private final TaskCompletionRepository completionRepository;
    private final SubjectService subjectService;
    private final Clock clock;

    public TaskService(TaskRepository taskRepository,
                       TaskCompletionRepository completionRepository,
                       SubjectService subjectService,
                       Clock clock) {
        this.taskRepository = taskRepository;
        this.completionRepository = completionRepository;
        this.subjectService = subjectService;
        this.clock = clock;
    }

    /** The current moment on the user's own clock; decides what "today" means for them. */
    public ZonedDateTime nowFor(User user) {
        ZoneId zone;
        try {
            zone = ZoneId.of(user.getTimezone());
        } catch (DateTimeException | NullPointerException e) {
            zone = ZoneOffset.UTC;
        }
        return clock.instant().atZone(zone);
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> list(User user) {
        List<Task> tasks = taskRepository.findByUserOrderBySortOrderAscIdAsc(user);
        if (tasks.isEmpty()) {
            return List.of();
        }
        ZonedDateTime now = nowFor(user);
        Map<Long, Set<LocalDate>> completions = completionsOf(tasks, now.toLocalDate());

        return tasks.stream()
                .map(task -> toResponse(task, completions.getOrDefault(task.getId(), Set.of()), now))
                .toList();
    }

    @Transactional
    public TaskResponse create(User user, TaskRequest request) {
        if (taskRepository.countByUser(user) >= MAX_TASKS_PER_USER) {
            throw new BadRequestException("You can have at most " + MAX_TASKS_PER_USER + " tasks");
        }
        Task task = new Task();
        task.setUser(user);
        task.setSortOrder((int) taskRepository.countByUser(user));
        apply(task, request, user);
        return toResponse(taskRepository.save(task), Set.of(), nowFor(user));
    }

    @Transactional
    public TaskResponse update(User user, Long taskId, TaskRequest request) {
        Task task = getForUser(taskId, user);
        apply(task, request, user);
        taskRepository.save(task);
        return view(task, user);
    }

    @Transactional
    public void delete(User user, Long taskId) {
        taskRepository.delete(getForUser(taskId, user));
    }

    /** Ticks or unticks a task for today. Unticking a one-off task clears it completely. */
    @Transactional
    public TaskResponse setDone(User user, Long taskId, boolean done) {
        Task task = getForUser(taskId, user);
        LocalDate today = nowFor(user).toLocalDate();

        if (done) {
            boolean alreadyDone = task.isAutoReset()
                    ? completionRepository.existsByTaskAndCompletedOn(task, today)
                    : completionRepository.existsByTask(task);
            if (!alreadyDone) {
                completionRepository.save(new TaskCompletion(task, today));
            }
        } else if (task.isAutoReset()) {
            completionRepository.deleteForDay(task, today);
        } else {
            completionRepository.deleteAllFor(task);
        }
        return view(task, user);
    }

    /** Saves a drag-and-drop order. Ids that are not the user's own tasks are ignored. */
    @Transactional
    public void reorder(User user, List<Long> orderedIds) {
        Map<Long, Task> own = taskRepository.findByUserOrderBySortOrderAscIdAsc(user).stream()
                .collect(Collectors.toMap(Task::getId, task -> task));
        int position = 0;
        for (Long id : orderedIds) {
            Task task = own.get(id);
            if (task != null) {
                task.setSortOrder(position++);
            }
        }
        taskRepository.saveAll(own.values());
    }

    /** Whether the task counts as done on the given day (habits) or at all (one-off tasks). */
    @Transactional(readOnly = true)
    public boolean isDone(Task task, LocalDate day) {
        return task.isAutoReset()
                ? completionRepository.existsByTaskAndCompletedOn(task, day)
                : completionRepository.existsByTask(task);
    }

    private TaskResponse view(Task task, User user) {
        ZonedDateTime now = nowFor(user);
        Set<LocalDate> days = completionsOf(List.of(task), now.toLocalDate()).getOrDefault(task.getId(), Set.of());
        return toResponse(task, days, now);
    }

    private void apply(Task task, TaskRequest request, User user) {
        task.setTitle(request.title().trim());
        task.setNotes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim());
        task.setSubject(request.subjectId() == null ? null
                : subjectService.getSubjectByIdForUser(request.subjectId(), user));
        task.setAutoReset(request.autoReset());
        task.setDueTime(request.dueTime());
        task.setReminderEnabled(request.reminderEnabled() && request.dueTime() != null);

        if (request.autoReset()) {
            List<Integer> days = request.repeatDays() == null ? List.of() : request.repeatDays();
            task.setRepeatDays(days.isEmpty() || new HashSet<>(days).size() == 7 ? null
                    : days.stream().distinct().sorted().map(String::valueOf).collect(Collectors.joining(",")));
            task.setDueDate(null);
        } else {
            task.setRepeatDays(null);
            task.setDueDate(request.dueDate());
        }
    }

    private Task getForUser(Long taskId, User user) {
        Task task = taskRepository.findById(taskId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        if (!task.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("You do not have permission to use this task");
        }
        return task;
    }

    /** Habits: completions in the streak window. One-off tasks: any completion ever. */
    private Map<Long, Set<LocalDate>> completionsOf(List<Task> tasks, LocalDate today) {
        Map<Long, Set<LocalDate>> byTask = new HashMap<>();

        List<Task> habits = tasks.stream().filter(Task::isAutoReset).toList();
        List<Task> oneOffs = tasks.stream().filter(task -> !task.isAutoReset()).toList();

        if (!habits.isEmpty()) {
            completionRepository.findRecent(habits, today.minusDays(STREAK_LOOKBACK_DAYS))
                    .forEach(c -> byTask.computeIfAbsent(c.getTask().getId(), id -> new HashSet<>()).add(c.getCompletedOn()));
        }
        if (!oneOffs.isEmpty()) {
            completionRepository.findAllFor(oneOffs)
                    .forEach(c -> byTask.computeIfAbsent(c.getTask().getId(), id -> new HashSet<>()).add(c.getCompletedOn()));
        }
        return byTask;
    }

    private TaskResponse toResponse(Task task, Set<LocalDate> completedDays, ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        LocalTime time = now.toLocalTime();

        boolean done = task.isAutoReset() ? completedDays.contains(today) : !completedDays.isEmpty();
        boolean scheduledToday = task.isScheduledOn(today);

        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getNotes(),
                task.getSubject() == null ? null : task.getSubject().getId(),
                task.getSubject() == null ? null : task.getSubject().getName(),
                task.isAutoReset(),
                task.isAutoReset() ? task.repeatDayNumbers() : List.of(),
                task.getDueDate(),
                task.getDueTime(),
                task.isReminderEnabled(),
                done,
                scheduledToday,
                !done && isOverdue(task, today, time),
                task.isAutoReset() ? streak(task, completedDays, today) : 0);
    }

    static boolean isOverdue(Task task, LocalDate today, LocalTime time) {
        if (task.isAutoReset()) {
            return task.isScheduledOn(today) && task.getDueTime() != null && !time.isBefore(task.getDueTime());
        }
        if (task.getDueDate() == null) {
            return false;
        }
        return today.isAfter(task.getDueDate())
                || (today.equals(task.getDueDate()) && task.getDueTime() != null && !time.isBefore(task.getDueTime()));
    }

    /** Scheduled days in a row that were ticked, ending today (or yesterday if today is still open). */
    static int streak(Task task, Set<LocalDate> completedDays, LocalDate today) {
        int streak = 0;
        LocalDate day = completedDays.contains(today) ? today : today.minusDays(1);

        for (int i = 0; i < STREAK_LOOKBACK_DAYS; i++, day = day.minusDays(1)) {
            if (!task.isScheduledOn(day)) {
                continue;
            }
            if (!completedDays.contains(day)) {
                break;
            }
            streak++;
        }
        return streak;
    }
}
