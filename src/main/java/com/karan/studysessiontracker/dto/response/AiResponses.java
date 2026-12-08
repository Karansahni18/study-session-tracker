package com.karan.studysessiontracker.dto.response;

import java.time.Instant;
import java.util.List;

/** Response bodies of the AI tutor endpoints. */
public final class AiResponses {

    private AiResponses() {
    }

    /** @param configured false when the server has no AI key, so the page can explain instead of failing */
    public record Status(boolean configured, String model, int dailyLimit, long usedToday) {
    }

    public record Conversation(Long id, String title, String topic, Long subjectId, String subjectName, Instant updatedAt) {
    }

    public record Message(Long id, String role, String content, Instant createdAt) {
    }

    public record ConversationDetail(Conversation conversation, List<Message> messages) {
    }

    /** correctIndex and explanation stay null until the set has been submitted. */
    public record Question(Long id, int position, String prompt, List<String> options,
                           Integer chosenIndex, Integer correctIndex, String explanation) {
    }

    /** @param questions null in the history list, filled in when a single set is returned */
    public record PracticeSet(Long id, String topic, String difficulty, String subjectName, int questionCount,
                              Integer correctCount, boolean completed, Instant createdAt, List<Question> questions) {
    }
}
