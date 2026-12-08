package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.Task;
import com.karan.studysessiontracker.repository.TaskRepository;
import com.karan.studysessiontracker.service.notification.ReminderMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Every few minutes, finds tasks whose due time has passed without being ticked and reminds
 * their owners, once per day per channel.
 * <p>
 * It loads every task that has a reminder and checks each against its owner's local time.
 * That is fine for thousands of tasks; beyond that the query should pre-filter by time.
 */
@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** A one-off task with a due date is chased on the due day and for this many days after it. */
    static final int ONE_OFF_FOLLOW_UP_DAYS = 2;

    private final TaskRepository taskRepository;
    private final TaskService taskService;
    private final NotificationService notificationService;

    public ReminderService(TaskRepository taskRepository,
                           TaskService taskService,
                           NotificationService notificationService) {
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.notificationService = notificationService;
    }

    @Scheduled(fixedDelayString = "${app.reminders.interval-ms:300000}",
            initialDelayString = "${app.reminders.initial-delay-ms:60000}")
    public void run() {
        try {
            int sent = sendDueReminders();
            if (sent > 0) {
                log.info("Sent {} task reminder(s)", sent);
            }
        } catch (RuntimeException e) {
            log.warn("Reminder run failed: {}", e.getMessage());
        }
    }

    /** @return the number of messages sent, counting each channel separately */
    @Transactional
    public int sendDueReminders() {
        int sent = 0;
        for (Task task : taskRepository.findReminderCandidates()) {
            ZonedDateTime now = taskService.nowFor(task.getUser());
            LocalDate today = now.toLocalDate();
            LocalTime time = now.toLocalTime();

            if (!isDueForReminder(task, today, time)
                    || task.getUser().isQuietAt(time)
                    || taskService.isDone(task, today)) {
                continue;
            }
            sent += notificationService.remind(task, today, messageFor(task));
        }
        return sent;
    }

    static boolean isDueForReminder(Task task, LocalDate today, LocalTime time) {
        if (task.getDueTime() == null || time.isBefore(task.getDueTime())) {
            return false;
        }
        if (task.isAutoReset()) {
            return task.isScheduledOn(today);
        }
        if (task.getDueDate() == null) {
            // No date: a gentle daily nudge at the chosen time until it is done.
            return true;
        }
        return !today.isBefore(task.getDueDate())
                && !today.isAfter(task.getDueDate().plusDays(ONE_OFF_FOLLOW_UP_DAYS));
    }

    private static ReminderMessage messageFor(Task task) {
        return new ReminderMessage(
                "Reminder: " + task.getTitle(),
                "\"" + task.getTitle() + "\" was planned for " + task.getDueTime().format(TIME)
                        + " and is not ticked off yet.",
                "/tasks");
    }
}
