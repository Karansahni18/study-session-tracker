package com.karan.studysessiontracker.dto;

import com.karan.studysessiontracker.integration.judge.CodeLanguage;
import com.karan.studysessiontracker.integration.judge.RunResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/** Request and response bodies of the Code Lab endpoints. */
public final class CodeLabDtos {

    /** Source files larger than this are refused. */
    public static final int MAX_CODE_LENGTH = 64_000;

    private CodeLabDtos() {
    }

    /* ---------- requests ---------- */

    public record CodeRequest(
            @NotNull(message = "Language is required") CodeLanguage language,
            @NotBlank(message = "Write some code first")
            @Size(max = MAX_CODE_LENGTH, message = "Code must not exceed 64,000 characters") String code,
            @Size(max = 20_000, message = "Input must not exceed 20,000 characters") String stdin) {
    }

    public record HandleRequest(
            @Size(max = 40, message = "Handle is too long")
            @Pattern(regexp = "^[A-Za-z0-9_.-]*$", message = "That does not look like a Codeforces handle") String handle) {
    }

    public record TestCaseInput(
            @NotNull(message = "Input is required") @Size(max = 300_000) String input,
            @NotNull(message = "Expected output is required") @Size(max = 300_000) String output,
            boolean sample) {
    }

    /** Used by admins to create or replace a problem. */
    public record ProblemInput(
            @NotBlank(message = "Slug is required")
            @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "Slug must be lower-case words joined by dashes")
            @Size(max = 80) String slug,
            @NotBlank(message = "Title is required") @Size(max = 150) String title,
            @NotBlank @Pattern(regexp = "EASY|MEDIUM|HARD", message = "Difficulty must be EASY, MEDIUM or HARD") String difficulty,
            @NotBlank @Pattern(regexp = "DSA|ML", message = "Category must be DSA or ML") String category,
            @Size(max = 10) List<@Size(max = 30) String> tags,
            @NotBlank(message = "Statement is required") @Size(max = 20_000) String statement,
            boolean published,
            @NotEmpty(message = "Add at least one test case") @Size(max = 30) List<@Valid TestCaseInput> tests) {
    }

    /* ---------- responses ---------- */

    public record LanguageInfo(CodeLanguage id, String label, String starterCode) {
    }

    /** @param status null if never attempted, otherwise "SOLVED" or "ATTEMPTED" */
    public record ProblemSummary(Long id, String slug, String title, String difficulty, String category,
                                 List<String> tags, String status) {
    }

    /** A problem as listed on the admin screen: drafts included, with how many tests it has. */
    public record AdminProblem(Long id, String slug, String title, String difficulty, String category,
                               boolean published, int testCount) {
    }

    public record Sample(String input, String output) {
    }

    public record ProblemDetail(ProblemSummary problem, String statement, List<Sample> samples,
                                int hiddenTestCount, List<LanguageInfo> languages) {
    }

    public record RunOutput(RunResult.Status status, String stdout, String errorOutput,
                            Integer timeMs, Integer memoryKb) {
        public static RunOutput from(RunResult result) {
            return new RunOutput(result.status(), result.stdout(), result.errorOutput(), result.timeMs(), result.memoryKb());
        }
    }

    public record SampleResult(String input, String expected, RunOutput run, boolean passed) {
    }

    /**
     * @param failedCase position of the first failing test (1-based), or null if all passed
     * @param failure    details of that test; input and expected output are only included for sample tests
     */
    public record SubmissionResult(Long id, String verdict, int passed, int total, Integer runtimeMs,
                                   Integer failedCase, SampleResult failure) {
    }

    public record SubmissionSummary(Long id, String language, String verdict, int passed, int total,
                                    Integer runtimeMs, Instant createdAt, String code) {
    }

    public record Progress(int solved, int total, int easySolved, int mediumSolved, int hardSolved) {
    }

    public record CodeforcesProblem(String id, String name, Integer rating, List<String> tags,
                                    int solvedCount, String url, boolean solved) {
    }

    public record CodeforcesPage(List<CodeforcesProblem> content, int page, int totalPages, long totalElements,
                                 String handle, int solvedByYou, String notice) {
    }
}
