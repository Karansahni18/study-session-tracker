package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.entity.Announcement;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.ClientInfo;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.AnnouncementService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

@RestController
public class AnnouncementController {

    public record AnnouncementRequest(
            @NotBlank(message = "Title is required") @Size(max = 150, message = "Title must not exceed 150 characters") String title,
            @NotBlank(message = "Write the announcement") @Size(max = 2000, message = "Text must not exceed 2000 characters") String body,
            @Min(value = 1, message = "Keep it up for at least a day") @Max(value = 365, message = "At most a year") Integer expiresInDays) {
    }

    public record AnnouncementResponse(Long id, String title, String body, String authorName, Instant createdAt, Instant expiresAt) {
        static AnnouncementResponse from(Announcement a) {
            return new AnnouncementResponse(a.getId(), a.getTitle(), a.getBody(), a.getAuthorName(), a.getCreatedAt(), a.getExpiresAt());
        }
    }

    private final AnnouncementService announcementService;

    public AnnouncementController(AnnouncementService announcementService) {
        this.announcementService = announcementService;
    }

    /** What every signed-in user sees on their dashboard. */
    @GetMapping("/api/announcements")
    public ResponseEntity<List<AnnouncementResponse>> active() {
        return ResponseEntity.ok(announcementService.active().stream().map(AnnouncementResponse::from).toList());
    }

    /** Everything, expired ones included, for the admin screen. */
    @GetMapping("/api/admin/announcements")
    public ResponseEntity<List<AnnouncementResponse>> all() {
        return ResponseEntity.ok(announcementService.all().stream().map(AnnouncementResponse::from).toList());
    }

    @PostMapping("/api/admin/announcements")
    public ResponseEntity<AnnouncementResponse> publish(@CurrentUser User admin, @Valid @RequestBody AnnouncementRequest request,
                                                        HttpServletRequest http) {
        return ResponseEntity.ok(AnnouncementResponse.from(announcementService.publish(
                admin, request.title(), request.body(), request.expiresInDays(), ClientInfo.from(http))));
    }

    @DeleteMapping("/api/admin/announcements/{id}")
    public ResponseEntity<Void> remove(@CurrentUser User admin, @PathVariable Long id, HttpServletRequest http) {
        announcementService.remove(admin, id, ClientInfo.from(http));
        return ResponseEntity.noContent().build();
    }
}
