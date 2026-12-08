package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.SubjectService;
import com.karan.studysessiontracker.dto.request.SubjectRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.karan.studysessiontracker.dto.response.SubjectResponse;

import java.util.List;

@RestController 
@RequestMapping("/api/subjects")
public class SubjectController {
    
    private final SubjectService subjectService;

    public SubjectController(SubjectService subjectService) {
        this.subjectService = subjectService;
    }

    @PostMapping
    public ResponseEntity<SubjectResponse> createSubject(@CurrentUser User user, @Valid @RequestBody SubjectRequest request) {
        Subject subject = new Subject();
        subject.setName(request.getName());
        subject.setUser(user);

        Subject saved = subjectService.createSubject(subject);
        return ResponseEntity.ok(new SubjectResponse(saved.getId(), saved.getName()));
    }

    @GetMapping
    public ResponseEntity<List<SubjectResponse>> getMySubjects(@CurrentUser User user) {
        List<SubjectResponse> subjects = subjectService.getSubjectsForUser(user).stream()
                .map(s -> new SubjectResponse(s.getId(), s.getName()))
                .toList();
        return ResponseEntity.ok(subjects);
    }

    @PutMapping("/{id}")
    public ResponseEntity<SubjectResponse> updateSubject(
            @CurrentUser User user,
            @PathVariable Long id,
            @Valid @RequestBody SubjectRequest request) {
        Subject updated = subjectService.updateSubject(id, request.getName(), user);
        return ResponseEntity.ok(new SubjectResponse(updated.getId(), updated.getName()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteSubject(
            @CurrentUser User user,
            @PathVariable Long id) {
        subjectService.deleteSubject(id, user);
        return ResponseEntity.noContent().build();
    }

}
