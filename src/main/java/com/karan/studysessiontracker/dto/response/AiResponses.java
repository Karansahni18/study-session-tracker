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

    /**
     * Everything that reveals the answer (correctIndex, expectedAnswer, correct, feedback, explanation)
     * stays null until the set has been submitted.
     *
     * @param type "MCQ" (pick one of the options) or "SHORT" (write an answer, marked by the AI)
     */
    public record Question(Long id, int position, String type, String prompt, List<String> options,
                           Integer chosenIndex, String answerText, Integer correctIndex, String expectedAnswer,
                           Boolean correct, String feedback, String explanation) {
    }

    /** How the user has done on one topic across their submitted practice sets. */
    public record TopicResult(String topic, int sets, int questions, int correct, int accuracyPercent) {
    }

    /** @param questions null in the history list, filled in when a single set is returned */
    public record PracticeSet(Long id, String topic, String difficulty, String subjectName, int questionCount,
                              Integer correctCount, boolean completed, Instant createdAt, List<Question> questions) {
    }
}
