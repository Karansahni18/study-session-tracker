package com.karan.studysessiontracker.service.notification;

/** @param link path inside the app the message points to, e.g. "/tasks" */
public record ReminderMessage(String title, String body, String link) {
}
