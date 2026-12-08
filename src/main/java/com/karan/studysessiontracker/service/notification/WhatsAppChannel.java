package com.karan.studysessiontracker.service.notification;

import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.integration.twilio.TwilioClient;
import org.springframework.stereotype.Component;

/**
 * WhatsApp messages, sent through Twilio. Switched off until the server has Twilio credentials and a sender
 * for this channel, and only ever sent to a phone number its owner has confirmed with a code.
 */
@Component
public class WhatsAppChannel implements NotificationChannel {

    public static final String ID = "WHATSAPP";

    private final TwilioClient twilio;

    public WhatsAppChannel(TwilioClient twilio) {
        this.twilio = twilio;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean isAvailable() {
        return twilio.canSendWhatsApp();
    }

    @Override
    public boolean wantedBy(User user) {
        return user.isNotifyWhatsapp() && user.getPhone() != null && user.isPhoneVerified();
    }

    @Override
    public void send(User user, ReminderMessage message) {
        twilio.sendWhatsApp(user.getPhone(), message.title() + "\n" + message.body());
    }
}
