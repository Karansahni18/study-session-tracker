package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.entity.Announcement;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.repository.AnnouncementRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Notices from admins to all users. Anyone signed in can read the active ones; only admins write them. */
@Service
public class AnnouncementService {

    private final AnnouncementRepository announcementRepository;
    private final AuditService auditService;

    public AnnouncementService(AnnouncementRepository announcementRepository, AuditService auditService) {
        this.announcementRepository = announcementRepository;
        this.auditService = auditService;
    }

    /** The newest notices that have not expired. */
    @Transactional(readOnly = true)
    public List<Announcement> active() {
        return announcementRepository.findActive(Instant.now(), PageRequest.of(0, 5));
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<Announcement> all() {
        return announcementRepository.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, 50));
    }

    /** @param expiresInDays how long the notice stays up; null keeps it until it is removed */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public Announcement publish(User admin, String title, String body, Integer expiresInDays, ClientInfo client) {
        Announcement announcement = new Announcement();
        announcement.setTitle(title.trim());
        announcement.setBody(body.trim());
        announcement.setAuthorName(admin.getDisplayName() != null ? admin.getDisplayName() : admin.getUsername());
        announcement.setExpiresAt(expiresInDays == null ? null : Instant.now().plus(Duration.ofDays(expiresInDays)));
        announcement = announcementRepository.save(announcement);
        auditService.record("ANNOUNCEMENT_PUBLISHED", admin, null, announcement.getTitle(), client);
        return announcement;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void remove(User admin, Long id, ClientInfo client) {
        Announcement announcement = announcementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Announcement not found"));
        announcementRepository.delete(announcement);
        auditService.record("ANNOUNCEMENT_REMOVED", admin, null, announcement.getTitle(), client);
    }
}
