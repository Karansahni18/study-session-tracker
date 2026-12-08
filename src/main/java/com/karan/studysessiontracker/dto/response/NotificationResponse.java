package com.karan.studysessiontracker.dto.response;

import com.karan.studysessiontracker.entity.Notification;

import java.time.Instant;

public record NotificationResponse(Long id, String type, String title, String body, String link,
                                   boolean read, Instant createdAt) {

    public static NotificationResponse from(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
