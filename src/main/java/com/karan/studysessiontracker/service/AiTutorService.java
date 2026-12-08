package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.config.AppProperties;
import com.karan.studysessiontracker.dto.request.AiRequests;
import com.karan.studysessiontracker.dto.response.AiResponses;
import com.karan.studysessiontracker.entity.AiConversation;
import com.karan.studysessiontracker.entity.AiMessage;
import com.karan.studysessiontracker.entity.Subject;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;
import com.karan.studysessiontracker.exception.FeatureUnavailableException;
import com.karan.studysessiontracker.exception.RateLimitedException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.integration.ai.AiProvider;
import com.karan.studysessiontracker.integration.ai.ChatMessage;
import com.karan.studysessiontracker.repository.AiConversationRepository;
import com.karan.studysessiontracker.repository.AiMessageRepository;
import com.karan.studysessiontracker.repository.PracticeSetRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/** Conversations with the AI tutor: who owns them, what the model is told, and the daily allowance. */
@Service
public class AiTutorService {

    static final String DEFAULT_TITLE = "New chat";

    /** How much earlier conversation is sent along with each new question. */
    private static final int HISTORY_MESSAGES = 20;
    private static final int HISTORY_CHARACTERS = 24_000;

    /** What the controller needs to ask the model: where to store the reply, and the messages to send. */
    public record Turn(Long conversationId, List<ChatMessage> messages) {
    }

    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final PracticeSetRepository practiceSetRepository;
    private final SubjectService subjectService;
    private final TaskService taskService;
    private final AiProvider provider;
    private final int dailyLimit;

    public AiTutorService(AiConversationRepository conversationRepository,
                          AiMessageRepository messageRepository,
                          PracticeSetRepository practiceSetRepository,
                          SubjectService subjectService,
                          TaskService taskService,
                          AiProvider provider,
                          AppProperties properties) {
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.practiceSetRepository = practiceSetRepository;
        this.subjectService = subjectService;
        this.taskService = taskService;
        this.provider = provider;
        this.dailyLimit = properties.ai().dailyMessageLimit();
    }

    @Transactional(readOnly = true)
    public AiResponses.Status status(User user) {
        return new AiResponses.Status(provider.isConfigured(), provider.modelName(), dailyLimit, usedToday(user));
    }

    /** Refuses the request when the tutor is not set up or the user has used up today's allowance. */
    @Transactional(readOnly = true)
    public void requireAvailable(User user) {
        if (!provider.isConfigured()) {
            throw new FeatureUnavailableException("The AI tutor is not configured on this server");
        }
        if (usedToday(user) >= dailyLimit) {
            throw new RateLimitedException("You have used today's " + dailyLimit
                    + " AI requests. The allowance resets at midnight");
        }
    }

    @Transactional(readOnly = true)
    public List<AiResponses.Conversation> list(User user) {
        return conversationRepository.findTop50ByUserOrderByUpdatedAtDescIdDesc(user).stream()
                .map(AiTutorService::toResponse)
                .toList();
    }

    @Transactional
    public AiResponses.Conversation create(User user, AiRequests.NewConversation request) {
        AiConversation conversation = new AiConversation();
        conversation.setUser(user);
        conversation.setTitle(DEFAULT_TITLE);
        conversation.setTopic(request.topic() == null || request.topic().isBlank() ? null : request.topic().trim());
        conversation.setSubject(request.subjectId() == null ? null
                : subjectService.getSubjectByIdForUser(request.subjectId(), user));
        return toResponse(conversationRepository.save(conversation));
    }

    @Transactional(readOnly = true)
    public AiResponses.ConversationDetail get(User user, Long conversationId) {
        AiConversation conversation = getForUser(conversationId, user);
        List<AiResponses.Message> messages = messageRepository.findByConversationOrderByIdAsc(conversation).stream()
                .map(m -> new AiResponses.Message(m.getId(), m.getRole(), m.getContent(), m.getCreatedAt()))
                .toList();
        return new AiResponses.ConversationDetail(toResponse(conversation), messages);
    }

    @Transactional
    public void delete(User user, Long conversationId) {
        conversationRepository.delete(getForUser(conversationId, user));
    }

    /**
     * Records the user's question and assembles what to send to the model.
     * The reply is generated outside this transaction (it can take a while) and stored with {@link #saveReply}.
     */
    @Transactional
    public Turn prepareTurn(User user, Long conversationId, String content) {
        requireAvailable(user);
        AiConversation conversation = getForUser(conversationId, user);

        String question = content.trim();
        messageRepository.save(new AiMessage(conversation, AiMessage.USER, question));

        if (DEFAULT_TITLE.equals(conversation.getTitle())) {
            conversation.setTitle(question.length() <= 60 ? question : question.substring(0, 57).trim() + "...");
        }
        conversation.setUpdatedAt(Instant.now());

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(ChatMessage.system(systemPrompt(user, conversation)));
        messages.addAll(recentHistory(conversation));
        return new Turn(conversation.getId(), messages);
    }

    @Transactional
    public void saveReply(Long conversationId, String reply) {
        conversationRepository.findById(conversationId).ifPresent(conversation -> {
            messageRepository.save(new AiMessage(conversation, AiMessage.ASSISTANT, reply));
            conversation.setUpdatedAt(Instant.now());
        });
    }

    /** Questions asked plus practice sets generated since the user's local midnight. */
    long usedToday(User user) {
        ZonedDateTime now = taskService.nowFor(user);
        Instant since = now.toLocalDate().atStartOfDay(now.getZone()).toInstant();
        return messageRepository.countUserMessagesSince(user, since)
                + practiceSetRepository.countByUserAndCreatedAtGreaterThanEqual(user, since);
    }

    /** The most recent messages, newest question included, trimmed so the request stays a sensible size. */
    private List<ChatMessage> recentHistory(AiConversation conversation) {
        List<AiMessage> all = messageRepository.findByConversationOrderByIdAsc(conversation);
        List<ChatMessage> recent = new ArrayList<>();
        int characters = 0;

        for (int i = all.size() - 1; i >= 0 && recent.size() < HISTORY_MESSAGES; i--) {
            AiMessage message = all.get(i);
            characters += message.getContent().length();
            if (characters > HISTORY_CHARACTERS && !recent.isEmpty()) {
                break;
            }
            recent.add(0, new ChatMessage(message.getRole(), message.getContent()));
        }
        return recent;
    }

    static String systemPrompt(User user, AiConversation conversation) {
        Subject subject = conversation.getSubject();
        StringBuilder prompt = new StringBuilder("""
                You are a patient, rigorous study tutor inside a study-tracking app. A student is asking you \
                for help. Your goal is that they understand, not just that they get an answer.

                How to help:
                - Answer the question that was asked first, then add what helps it make sense.
                - Explain step by step, in plain words, with a short worked example when it helps.
                - If the student asks to be quizzed or to practise, ask one question at a time, wait for \
                their answer, then tell them whether it is right and why.
                - If they are solving a problem themselves, give a hint first; give the full solution when \
                they ask for it or are clearly stuck.
                - If you are not sure something is correct, say so plainly instead of guessing.
                - Keep answers focused. Do not pad them.
                - Write maths in LaTeX between $ signs ($x^2$ inline, $$...$$ on its own line) and code in \
                fenced code blocks that name the language.
                - Reply in the language the student writes in.
                - Stay on studying and learning. If asked for something unrelated or harmful, say briefly \
                that you can only help with studying.
                """);

        prompt.append("\nAbout this student and chat:\n");
        prompt.append("- The student is ").append(user.getUserType() == UserType.DEVELOPER
                ? "learning software development; code examples are welcome.\n"
                : "not a programmer; avoid code unless they ask for it.\n");
        if (subject != null) {
            prompt.append("- Subject: ").append(subject.getName()).append('\n');
        }
        if (conversation.getTopic() != null) {
            prompt.append("- Topic: ").append(conversation.getTopic()).append('\n');
        }
        return prompt.toString();
    }

    private AiConversation getForUser(Long conversationId, User user) {
        AiConversation conversation = conversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResourceNotFoundException("Conversation not found"));
        if (!conversation.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedAccessException("You do not have permission to open this conversation");
        }
        return conversation;
    }

    private static AiResponses.Conversation toResponse(AiConversation c) {
        return new AiResponses.Conversation(c.getId(), c.getTitle(), c.getTopic(),
                c.getSubject() == null ? null : c.getSubject().getId(),
                c.getSubject() == null ? null : c.getSubject().getName(),
                c.getUpdatedAt());
    }
}
