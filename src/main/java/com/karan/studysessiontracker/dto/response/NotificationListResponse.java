package com.karan.studysessiontracker.dto.response;

import java.util.List;

public record NotificationListResponse(List<NotificationResponse> items, long unreadCount) {
}
