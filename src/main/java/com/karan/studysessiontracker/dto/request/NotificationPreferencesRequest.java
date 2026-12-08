package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.Pattern;

import java.time.LocalTime;

public record NotificationPreferencesRequest(
        boolean email,
        boolean inApp,
        boolean sms,
        boolean whatsapp,
        LocalTime quietStart,
        LocalTime quietEnd,
        @Pattern(regexp = "^$|^\\+[1-9][0-9]{7,14}$", message = "Use the international format, e.g. +919876543210")
        String phone) {
}
