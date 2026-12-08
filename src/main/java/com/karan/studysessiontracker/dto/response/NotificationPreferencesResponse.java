package com.karan.studysessiontracker.dto.response;

import java.time.LocalTime;

/**
 * @param smsAvailable      false until the server has an SMS provider configured
 * @param whatsappAvailable false until the server has a WhatsApp provider configured
 * @param emailUsable       false while the user has no verified email address
 */
public record NotificationPreferencesResponse(
        boolean email,
        boolean inApp,
        boolean sms,
        boolean whatsapp,
        LocalTime quietStart,
        LocalTime quietEnd,
        String phone,
        boolean emailUsable,
        boolean smsAvailable,
        boolean whatsappAvailable) {
}
