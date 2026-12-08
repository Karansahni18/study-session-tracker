package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Request bodies of the AI tutor endpoints. */
public final class AiRequests {

    private AiRequests() {
    }

    /** Both fields are optional; they tell the tutor what the chat is about. */
    public record NewConversation(
            Long subjectId,
            @Size(max = 120, message = "Topic must not exceed 120 characters") String topic) {
    }

    public record SendMessage(
            @NotBlank(message = "Write a question first")
            @Size(max = 4000, message = "Message must not exceed 4000 characters") String content) {
    }

    public record NewPracticeSet(
            Long subjectId,
            @NotBlank(message = "Topic is required")
            @Size(max = 120, message = "Topic must not exceed 120 characters") String topic,
            @NotBlank(message = "Difficulty is required")
            @Pattern(regexp = "EASY|MEDIUM|HARD", message = "Difficulty must be EASY, MEDIUM or HARD") String difficulty,
            @Min(value = 3, message = "Ask for at least 3 questions")
            @Max(value = 10, message = "Ask for at most 10 questions") int count,
            @Pattern(regexp = "MCQ|SHORT|MIXED", message = "Format must be MCQ, SHORT or MIXED") String format) {
    }

    /**
     * One entry per question, in order.
     *
     * @param answers for multiple-choice questions the index of the chosen option; null if skipped or not multiple-choice
     * @param texts   for short-answer questions what the student wrote; may be left out when the set has none
     */
    public record PracticeAnswers(
            @NotNull(message = "Answers are required") @Size(max = 10) List<Integer> answers,
            @Size(max = 10) List<@Size(max = 2000, message = "An answer must not exceed 2000 characters") String> texts) {
    }
}
