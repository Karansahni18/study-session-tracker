package com.karan.studysessiontracker.service.notification;

import com.karan.studysessiontracker.entity.User;

/**
 * One way of reaching a user. To add a channel, implement this interface as a Spring bean:
 * the reminder job picks it up automatically.
 */
public interface NotificationChannel {

    /** Stable code stored in the send log, e.g. "EMAIL". */
    String id();

    /** Whether the server is set up to use this channel at all. */
    boolean isAvailable();

    /** Whether this user has switched the channel on and can be reached through it. */
    boolean wantedBy(User user);

    void send(User user, ReminderMessage message);
}
