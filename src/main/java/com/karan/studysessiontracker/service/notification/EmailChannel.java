package com.karan.studysessiontracker.service.notification;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.service.EmailService;
import org.springframework.stereotype.Component;

/** Email, sent only to addresses the user has confirmed. */
@Component
public class EmailChannel implements NotificationChannel {

    public static final String ID = "EMAIL";

    private final EmailService emailService;
    private final String frontendUrl;

    public EmailChannel(EmailService emailService, AppProperties properties) {
        this.emailService = emailService;
        this.frontendUrl = properties.frontendUrl().replaceAll("/+$", "");
    }

    @Override
    public String id() {
        return ID;
    }

    /** Without a mail server the message is written to the log, which is what you want while developing. */
    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public boolean wantedBy(User user) {
        return user.isNotifyEmail() && user.getEmail() != null && user.isEmailVerified();
    }

    @Override
    public void send(User user, ReminderMessage message) {
        emailService.send(user.getEmail(), message.title(), message.title(), message.body(),
                "Open my tasks", frontendUrl + message.link());
    }
}
