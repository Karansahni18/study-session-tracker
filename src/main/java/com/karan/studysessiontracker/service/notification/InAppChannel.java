package com.karan.studysessiontracker.service.notification;

import com.karan.studysessiontracker.entity.Notification;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.repository.NotificationRepository;
import org.springframework.stereotype.Component;

/** The bell icon inside the app. */
@Component
public class InAppChannel implements NotificationChannel {

    public static final String ID = "IN_APP";

    private final NotificationRepository notificationRepository;

    public InAppChannel(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean wantedBy(User user) {
        return user.isNotifyInApp();
    }

    @Override
    public void send(User user, ReminderMessage message) {
        Notification notification = new Notification();
        notification.setUser(user);
        notification.setType("TASK_REMINDER");
        notification.setTitle(message.title());
        notification.setBody(message.body());
        notification.setLink(message.link());
        notificationRepository.save(notification);
    }
}
