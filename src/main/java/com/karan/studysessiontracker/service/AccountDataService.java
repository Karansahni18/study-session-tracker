package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.response.UserResponse;
import com.karan.studysessiontracker.entity.AiConversation;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.repository.AiConversationRepository;
import com.karan.studysessiontracker.repository.AiMessageRepository;
import com.karan.studysessiontracker.repository.StudySessionRepository;
import com.karan.studysessiontracker.repository.SubjectRepository;
import com.karan.studysessiontracker.repository.TaskRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import com.karan.studysessiontracker.security.ClientInfo;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A user's right to take their data with them, and to have it erased. */
@Service
public class AccountDataService {

    private final UserRepository userRepository;
    private final SubjectRepository subjectRepository;
    private final StudySessionRepository sessionRepository;
    private final TaskRepository taskRepository;
    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public AccountDataService(UserRepository userRepository, SubjectRepository subjectRepository,
                              StudySessionRepository sessionRepository, TaskRepository taskRepository,
                              AiConversationRepository conversationRepository, AiMessageRepository messageRepository,
                              PasswordEncoder passwordEncoder, AuditService auditService) {
        this.userRepository = userRepository;
        this.subjectRepository = subjectRepository;
        this.sessionRepository = sessionRepository;
        this.taskRepository = taskRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    /** Everything the user has put into the app, as one JSON document. Secrets (password hash, tokens) are left out. */
    @Transactional(readOnly = true)
    public Map<String, Object> export(User user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("exportedAt", Instant.now());
        data.put("profile", UserResponse.from(user));

        data.put("subjects", subjectRepository.findByUser(user).stream()
                .map(subject -> Map.of("id", subject.getId(), "name", subject.getName()))
                .toList());

        data.put("studySessions", sessionRepository.findByUserOrderBySessionDateDescIdDesc(user, Pageable.unpaged())
                .stream()
                .map(session -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("date", session.getSessionDate());
                    item.put("subject", session.getSubject().getName());
                    item.put("topic", session.getTopic());
                    item.put("minutes", session.getDurationMinutes());
                    item.put("notes", session.getNotes());
                    return item;
                })
                .toList());

        data.put("tasks", taskRepository.findByUserOrderBySortOrderAscIdAsc(user).stream()
                .map(task -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("title", task.getTitle());
                    item.put("notes", task.getNotes());
                    item.put("repeats", task.isAutoReset());
                    item.put("repeatDays", task.isAutoReset() ? task.repeatDayNumbers() : List.of());
                    item.put("dueDate", task.getDueDate());
                    item.put("dueTime", task.getDueTime());
                    item.put("createdAt", task.getCreatedAt());
                    return item;
                })
                .toList());

        List<Map<String, Object>> conversations = new ArrayList<>();
        for (AiConversation conversation : conversationRepository.findTop50ByUserOrderByUpdatedAtDescIdDesc(user)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("title", conversation.getTitle());
            item.put("topic", conversation.getTopic());
            item.put("messages", messageRepository.findByConversationOrderByIdAsc(conversation).stream()
                    .map(message -> Map.of("role", message.getRole(), "content", message.getContent(),
                            "at", message.getCreatedAt()))
                    .toList());
            conversations.add(item);
        }
        data.put("tutorConversations", conversations);
        return data;
    }

    /**
     * Permanently deletes the caller's own account and everything in it.
     * The super admin cannot do this, so the app is never left without an owner.
     */
    @Transactional
    public void deleteOwnAccount(User current, String currentPassword, ClientInfo client) {
        User user = userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        if (user.getRole() == Role.SUPER_ADMIN) {
            throw new UnauthorizedAccessException("The super admin account cannot be deleted");
        }
        if (user.getPassword() != null
                && (currentPassword == null || !passwordEncoder.matches(currentPassword, user.getPassword()))) {
            throw new BadRequestException("Current password is incorrect");
        }

        sessionRepository.deleteByUser(user);
        subjectRepository.deleteByUser(user);
        // Tasks, tutor chats, submissions, tokens and linked accounts go with the row (ON DELETE CASCADE).
        userRepository.delete(user);

        auditService.record(AuditService.USER_DELETED, null, user.getId(), user.getUsername() + " deleted their own account", client);
    }
}
