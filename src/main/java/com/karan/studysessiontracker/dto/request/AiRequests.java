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
            @Max(value = 10, message = "Ask for at most 10 questions") int count) {
    }

    /** One entry per question, in order: the index of the chosen option, or null if skipped. */
    public record PracticeAnswers(@NotNull(message = "Answers are required") @Size(max = 10) List<Integer> answers) {
    }
}
