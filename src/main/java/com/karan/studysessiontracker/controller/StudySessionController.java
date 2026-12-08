package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.request.StudySessionRequest;
import com.karan.studysessiontracker.dto.response.PagedResponse;
import com.karan.studysessiontracker.dto.response.StudySessionResponse;
import com.karan.studysessiontracker.entity.StudySession;
import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.StudySessionService;
import com.karan.studysessiontracker.service.SubjectService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sessions")
public class StudySessionController {

    private final StudySessionService studySessionService;
    private final SubjectService subjectService;

    public StudySessionController(StudySessionService studySessionService,
                                  SubjectService subjectService) {
        this.studySessionService = studySessionService;
        this.subjectService = subjectService;
    }

    @PostMapping
    public ResponseEntity<StudySessionResponse> createSession(
            @CurrentUser User user,
            @Valid @RequestBody StudySessionRequest request) {
        Subject subject = subjectService.getSubjectByIdForUser(request.getSubjectId(), user);

        StudySession session = new StudySession();
        session.setTopic(request.getTopic());
        session.setDurationMinutes(request.getDurationMinutes());
        session.setSessionDate(request.getSessionDate());
        session.setNotes(request.getNotes());
        session.setUser(user);
        session.setSubject(subject);

        StudySession saved = studySessionService.createSession(session);
        return ResponseEntity.ok(toResponse(saved));
    }

    @GetMapping
    public ResponseEntity<PagedResponse<StudySessionResponse>> getMySessions(
            @CurrentUser User user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50));

        Page<StudySession> sessions = studySessionService.getSessionsForUser(user, pageable);

        PagedResponse<StudySessionResponse> response = new PagedResponse<>(
                sessions.getContent().stream().map(this::toResponse).toList(),
                sessions.getNumber(),
                sessions.getSize(),
                sessions.getTotalElements(),
                sessions.getTotalPages());

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{id}")
    public ResponseEntity<StudySessionResponse> getSession(
            @CurrentUser User user,
            @PathVariable Long id) {
        StudySession session = studySessionService.getSessionByIdForUser(id, user);
        return ResponseEntity.ok(toResponse(session));
    }

    private StudySessionResponse toResponse(StudySession s) {
        return new StudySessionResponse(
                s.getId(),
                s.getTopic(),
                s.getDurationMinutes(),
                s.getSessionDate(),
                s.getNotes(),
                s.getSubject().getName(),
                s.getSubject().getId());
    }

    @PutMapping("/{id}")
    public ResponseEntity<StudySessionResponse> updateSession(
            @CurrentUser User user,
            @PathVariable Long id,
            @Valid @RequestBody StudySessionRequest request) {
        Subject subject = subjectService.getSubjectByIdForUser(request.getSubjectId(), user);

        StudySession updated = studySessionService.updateSession(id, user, subject, request);
        return ResponseEntity.ok(toResponse(updated));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSession(
            @CurrentUser User user,
            @PathVariable Long id) {
        studySessionService.deleteSession(id, user);
        return ResponseEntity.noContent().build();
    }

}