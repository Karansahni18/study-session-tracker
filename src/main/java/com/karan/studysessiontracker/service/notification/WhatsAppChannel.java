package com.karan.studysessiontracker.service.notification;

import com.karan.studysessiontracker.entity.User;
import org.springframework.stereotype.Component;

/**
 * WhatsApp messages. Not connected yet: sending needs a paid provider account (Twilio), which is a later phase.
 * The channel already exists so preferences, the send log and the reminder job need no changes
 * when it is switched on; only {@link #isAvailable()} and {@link #send} change.
 */
@Component
public class WhatsAppChannel implements NotificationChannel {

    public static final String ID = "WHATSAPP";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean isAvailable() {
        return false;
    }

    @Override
    public boolean wantedBy(User user) {
        return user.isNotifyWhatsapp() && user.getPhone() != null;
    }

    @Override
    public void send(User user, ReminderMessage message) {
        throw new UnsupportedOperationException("WHATSAPP is not configured on this server");
    }
}
