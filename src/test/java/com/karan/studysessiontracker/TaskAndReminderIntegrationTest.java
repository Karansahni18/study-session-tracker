package com.karan.studysessiontracker;

import com.karan.studysessiontracker.dto.request.TaskRequest;
import com.karan.studysessiontracker.dto.response.TaskResponse;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.repository.NotificationLogRepository;
import com.karan.studysessiontracker.repository.TaskRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.service.NotificationService;
import com.karan.studysessiontracker.service.ReminderService;
import com.karan.studysessiontracker.service.TaskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** The checklist rules, with the clock under the test's control. */
@SpringBootTest
@ActiveProfiles("test")
class TaskAndReminderIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @MockitoBean
    private Clock clock;

    @Autowired
    private TaskService taskService;

    @Autowired
    private ReminderService reminderService;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private NotificationLogRepository logRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TaskRepository taskRepository;

    private User user;

    @BeforeEach
    void setUp() {
        // The reminder job looks at every user's tasks, so each case starts from an empty checklist.
        taskRepository.deleteAll();
        user = new User(null, "task_user" + COUNTER.incrementAndGet(), null, Role.USER);
        user.setTimezone("Asia/Kolkata");
        user = userRepository.save(user);
        // Monday 2026-12-07, 09:00 in India.
        setTime("2026-12-07T03:30:00Z");
    }

    @Test
    void habit_isDoneOnlyForTheDayItWasTicked_andResetsAtTheUsersMidnight() {
        TaskResponse habit = taskService.create(user, habit("Revise notes", null, null));
        assertFalse(habit.done());

        assertTrue(taskService.setDone(user, habit.id(), true).done());
        assertEquals(1, onlyTask().streak());

        // 23:30 the same evening in India: still done.
        setTime("2026-12-07T18:00:00Z");
        assertTrue(onlyTask().done());

        // 00:30 on Tuesday in India (still Monday in UTC): reset, streak kept.
        setTime("2026-12-07T19:00:00Z");
        TaskResponse nextDay = onlyTask();
        assertFalse(nextDay.done());
        assertEquals(1, nextDay.streak());

        assertEquals(2, taskService.setDone(user, habit.id(), true).streak());

        // Skipping Wednesday breaks the streak by Thursday.
        setTime("2026-12-10T03:30:00Z");
        assertEquals(0, onlyTask().streak());
    }

    @Test
    void oneOffTask_staysDoneOnLaterDays_untilUnticked() {
        TaskResponse task = taskService.create(user, oneOff("Submit assignment", null, null));
        taskService.setDone(user, task.id(), true);

        setTime("2026-12-20T03:30:00Z");
        assertTrue(onlyTask().done());

        assertFalse(taskService.setDone(user, task.id(), false).done());
    }

    @Test
    void weekdayHabit_isNotScheduledOnTheWeekend() {
        taskService.create(user, habit("Leetcode", List.of(1, 2, 3, 4, 5), LocalTime.of(8, 0)));

        assertTrue(onlyTask().scheduledToday());
        assertTrue(onlyTask().overdue());

        // Saturday 2026-12-12.
        setTime("2026-12-12T03:30:00Z");
        assertFalse(onlyTask().scheduledToday());
        assertFalse(onlyTask().overdue());
        assertEquals(0, reminderService.sendDueReminders());
    }

    @Test
    void reminder_goesOutOnceAfterTheDueTime_andNotForTickedTasks() {
        TaskResponse late = taskService.create(user, habit("Morning reading", null, LocalTime.of(8, 0)));
        TaskResponse ticked = taskService.create(user, habit("Stretch", null, LocalTime.of(8, 0)));
        taskService.create(user, habit("Evening recap", null, LocalTime.of(21, 0)));
        taskService.setDone(user, ticked.id(), true);

        // The user has no email, so only the in-app channel applies.
        assertEquals(1, reminderService.sendDueReminders());
        assertEquals(0, reminderService.sendDueReminders());

        var inbox = notificationService.list(user);
        assertEquals(1, inbox.unreadCount());
        assertEquals("Reminder: Morning reading", inbox.items().get(0).title());
        assertEquals(1, logRepository.findAll().stream().filter(l -> l.getTask().getId().equals(late.id())).count());

        // Next morning it is unticked again, so a new reminder is due.
        setTime("2026-12-08T03:30:00Z");
        assertEquals(2, reminderService.sendDueReminders());
    }

    @Test
    void reminder_respectsQuietHours_andTheInAppSwitch() {
        taskService.create(user, habit("Night revision", null, LocalTime.of(8, 0)));

        user.setQuietStart(LocalTime.of(8, 30));
        user.setQuietEnd(LocalTime.of(10, 0));
        user = userRepository.save(user);
        assertEquals(0, reminderService.sendDueReminders());

        // 10:30 in India: quiet hours are over, the reminder is delivered late rather than lost.
        setTime("2026-12-07T05:00:00Z");
        user.setNotifyInApp(false);
        user = userRepository.save(user);
        assertEquals(0, reminderService.sendDueReminders());

        user.setNotifyInApp(true);
        user = userRepository.save(user);
        assertEquals(1, reminderService.sendDueReminders());
    }

    @Test
    void oneOffTaskWithDueDate_isChasedFromTheDueDayForTwoMoreDaysOnly() {
        taskService.create(user, new TaskRequest("Pay exam fee", null, null, false, null,
                LocalDate.of(2026, 12, 9), LocalTime.of(8, 0), true));

        assertEquals(0, reminderService.sendDueReminders());            // Monday: not due yet
        setTime("2026-12-09T03:30:00Z");
        assertEquals(1, reminderService.sendDueReminders());            // Wednesday: due day
        assertTrue(onlyTask().overdue());
        setTime("2026-12-11T03:30:00Z");
        assertEquals(1, reminderService.sendDueReminders());            // Friday: last follow-up
        setTime("2026-12-12T03:30:00Z");
        assertEquals(0, reminderService.sendDueReminders());            // Saturday: stop nagging
    }

    @Test
    void aUserCannotTouchAnotherUsersTask() {
        TaskResponse mine = taskService.create(user, habit("Private", null, null));
        User stranger = userRepository.save(new User(null, "task_stranger" + COUNTER.incrementAndGet(), null, Role.USER));

        assertThrows(UnauthorizedAccessException.class, () -> taskService.setDone(stranger, mine.id(), true));
        assertThrows(UnauthorizedAccessException.class, () -> taskService.delete(stranger, mine.id()));
        assertTrue(taskService.list(stranger).isEmpty());
    }

    private TaskResponse onlyTask() {
        return taskService.list(user).get(0);
    }

    private void setTime(String instant) {
        when(clock.instant()).thenReturn(Instant.parse(instant));
    }

    private static TaskRequest habit(String title, List<Integer> days, LocalTime dueTime) {
        return new TaskRequest(title, null, null, true, days, null, dueTime, dueTime != null);
    }

    private static TaskRequest oneOff(String title, LocalDate dueDate, LocalTime dueTime) {
        return new TaskRequest(title, null, null, false, null, dueDate, dueTime, dueTime != null);
    }
}
