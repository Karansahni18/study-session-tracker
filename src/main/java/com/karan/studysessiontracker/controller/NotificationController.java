package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.response.NotificationListResponse;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.NotificationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The in-app notification list behind the bell icon. */
@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<NotificationListResponse> list(@CurrentUser User user) {
        return ResponseEntity.ok(notificationService.list(user));
    }

    @PostMapping("/{id}/read")
    public ResponseEntity<Void> markRead(@CurrentUser User user, @PathVariable Long id) {
        notificationService.markRead(user, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/read-all")
    public ResponseEntity<Void> markAllRead(@CurrentUser User user) {
        notificationService.markAllRead(user);
        return ResponseEntity.noContent().build();
    }
}
