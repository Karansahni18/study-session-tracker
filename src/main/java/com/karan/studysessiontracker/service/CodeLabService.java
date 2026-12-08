package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.CodeLabDtos.AdminProblem;
import com.karan.studysessiontracker.dto.CodeLabDtos.CodeRequest;
import com.karan.studysessiontracker.dto.CodeLabDtos.CodeforcesPage;
import com.karan.studysessiontracker.dto.CodeLabDtos.CodeforcesProblem;
import com.karan.studysessiontracker.dto.CodeLabDtos.LanguageInfo;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemDetail;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemInput;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemSummary;
import com.karan.studysessiontracker.dto.CodeLabDtos.Progress;
import com.karan.studysessiontracker.dto.CodeLabDtos.RunOutput;
import com.karan.studysessiontracker.dto.CodeLabDtos.Sample;
import com.karan.studysessiontracker.dto.CodeLabDtos.SampleResult;
import com.karan.studysessiontracker.dto.CodeLabDtos.SubmissionResult;
import com.karan.studysessiontracker.dto.CodeLabDtos.SubmissionSummary;
import com.karan.studysessiontracker.dto.CodeLabDtos.TestCaseInput;
import com.karan.studysessiontracker.entity.Problem;
import com.karan.studysessiontracker.entity.ProblemTestCase;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.Submission;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;
import com.karan.studysessiontracker.exception.BadRequestException;
import com.karan.studysessiontracker.exception.DuplicateResourceException;
import com.karan.studysessiontracker.exception.FeatureUnavailableException;
import com.karan.studysessiontracker.exception.RateLimitedException;
import com.karan.studysessiontracker.exception.ResourceNotFoundException;
import com.karan.studysessiontracker.exception.UnauthorizedAccessException;
import com.karan.studysessiontracker.integration.codeforces.CodeforcesClient;
import com.karan.studysessiontracker.integration.codeforces.CodeforcesClient.CfProblem;
import com.karan.studysessiontracker.integration.codeforces.CodeforcesClient.CodeforcesException;
import com.karan.studysessiontracker.integration.judge.CodeLanguage;
import com.karan.studysessiontracker.integration.judge.CodeRunner;
import com.karan.studysessiontracker.integration.judge.CodeRunnerException;
import com.karan.studysessiontracker.integration.judge.RunResult;
import com.karan.studysessiontracker.repository.ProblemRepository;
import com.karan.studysessiontracker.repository.ProblemTestCaseRepository;
import com.karan.studysessiontracker.repository.SubmissionRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Code Lab: problems, running code against them, and judging submissions.
 * It is open to accounts of type DEVELOPER only; the check is made here, on the server.
 */
@Service
public class CodeLabService {

    /** Each user may start this many executions (run, sample run or submit) per window. */
    static final int RUNS_PER_WINDOW = 30;
    static final Duration RUN_WINDOW = Duration.ofMinutes(10);
    private static final int CODEFORCES_PAGE_SIZE = 25;

    private final ProblemRepository problemRepository;
    private final ProblemTestCaseRepository testCaseRepository;
    private final SubmissionRepository submissionRepository;
    private final UserRepository userRepository;
    private final CodeRunner runner;
    private final CodeforcesClient codeforces;
    private final Map<Long, Deque<Long>> recentRuns = new ConcurrentHashMap<>();

    public CodeLabService(ProblemRepository problemRepository,
                          ProblemTestCaseRepository testCaseRepository,
                          SubmissionRepository submissionRepository,
                          UserRepository userRepository,
                          CodeRunner runner,
                          CodeforcesClient codeforces) {
        this.problemRepository = problemRepository;
        this.testCaseRepository = testCaseRepository;
        this.submissionRepository = submissionRepository;
        this.userRepository = userRepository;
        this.runner = runner;
        this.codeforces = codeforces;
    }

    /* ---------- problems ---------- */

    @Transactional(readOnly = true)
    public List<ProblemSummary> listProblems(User user) {
        requireDeveloper(user);
        Set<Long> solved = submissionRepository.findSolvedProblemIds(user);
        Set<Long> attempted = submissionRepository.findAttemptedProblemIds(user);
        boolean seesDrafts = user.getRole().isAtLeast(Role.ADMIN);

        return problemRepository.findAllByOrderByIdAsc().stream()
                .filter(problem -> problem.isPublished() || seesDrafts)
                .map(problem -> summary(problem, solved, attempted))
                .toList();
    }

    @Transactional(readOnly = true)
    public ProblemDetail getProblem(User user, String slug) {
        requireDeveloper(user);
        Problem problem = find(user, slug);
        List<ProblemTestCase> cases = testCaseRepository.findByProblemOrderByPositionAsc(problem);

        List<Sample> samples = cases.stream().filter(ProblemTestCase::isSample)
                .map(testCase -> new Sample(testCase.getInput(), testCase.getExpectedOutput()))
                .toList();

        return new ProblemDetail(
                summary(problem, submissionRepository.findSolvedProblemIds(user),
                        submissionRepository.findAttemptedProblemIds(user)),
                problem.getStatement(),
                samples,
                cases.size() - samples.size(),
                languagesFor(problem).stream()
                        .map(language -> new LanguageInfo(language, language.label(), language.starterCode()))
                        .toList());
    }

    @Transactional(readOnly = true)
    public Progress progress(User user) {
        requireDeveloper(user);
        Set<Long> solved = submissionRepository.findSolvedProblemIds(user);
        List<Problem> published = problemRepository.findAllByOrderByIdAsc().stream().filter(Problem::isPublished).toList();

        int easy = 0;
        int medium = 0;
        int hard = 0;
        for (Problem problem : published) {
            if (solved.contains(problem.getId())) {
                switch (problem.getDifficulty()) {
                    case "EASY" -> easy++;
                    case "MEDIUM" -> medium++;
                    default -> hard++;
                }
            }
        }
        return new Progress(easy + medium + hard, published.size(), easy, medium, hard);
    }

    /* ---------- running and judging ---------- */

    /** Runs the code once with the user's own input. Nothing is stored. */
    public RunOutput run(User user, CodeRequest request) {
        requireDeveloper(user);
        countRun(user);
        return RunOutput.from(execute(request.language(), request.code(), request.stdin()));
    }

    /** Runs the code against the problem's visible sample tests. Nothing is stored. */
    @Transactional(readOnly = true)
    public List<SampleResult> runSamples(User user, String slug, CodeRequest request) {
        requireDeveloper(user);
        Problem problem = find(user, slug);
        requireLanguage(problem, request.language());
        countRun(user);

        List<SampleResult> results = new ArrayList<>();
        for (ProblemTestCase testCase : testCaseRepository.findByProblemAndSampleTrueOrderByPositionAsc(problem)) {
            RunResult result = execute(request.language(), request.code(), testCase.getInput());
            boolean passed = result.status() == RunResult.Status.OK
                    && sameOutput(result.stdout(), testCase.getExpectedOutput());
            results.add(new SampleResult(testCase.getInput(), testCase.getExpectedOutput(), RunOutput.from(result), passed));

            if (result.status() == RunResult.Status.COMPILE_ERROR) {
                // It will not compile for the next sample either.
                break;
            }
        }
        return results;
    }

    /** Judges the code against every test, stopping at the first failure, and records the attempt. */
    @Transactional
    public SubmissionResult submit(User user, String slug, CodeRequest request) {
        requireDeveloper(user);
        Problem problem = find(user, slug);
        requireLanguage(problem, request.language());
        countRun(user);

        List<ProblemTestCase> cases = testCaseRepository.findByProblemOrderByPositionAsc(problem);
        int passed = 0;
        int slowest = 0;
        String verdict = Submission.ACCEPTED;
        Integer failedCase = null;
        SampleResult failure = null;

        for (ProblemTestCase testCase : cases) {
            RunResult result = execute(request.language(), request.code(), testCase.getInput());
            if (result.timeMs() != null) {
                slowest = Math.max(slowest, result.timeMs());
            }
            boolean ok = result.status() == RunResult.Status.OK
                    && sameOutput(result.stdout(), testCase.getExpectedOutput());
            if (ok) {
                passed++;
                continue;
            }

            verdict = result.status() == RunResult.Status.OK ? Submission.WRONG_ANSWER : result.status().name();
            failedCase = passed + 1;
            // Hidden tests stay hidden: only what the program itself produced is sent back for them.
            failure = testCase.isSample()
                    ? new SampleResult(testCase.getInput(), testCase.getExpectedOutput(), RunOutput.from(result), false)
                    : new SampleResult(null, null, new RunOutput(result.status(), null, result.errorOutput(),
                            result.timeMs(), result.memoryKb()), false);
            break;
        }

        Submission submission = new Submission();
        submission.setUser(user);
        submission.setProblem(problem);
        submission.setLanguage(request.language().name());
        submission.setCode(request.code());
        submission.setVerdict(verdict);
        submission.setPassedCount(passed);
        submission.setTotalCount(cases.size());
        submission.setRuntimeMs(slowest);
        submission = submissionRepository.save(submission);

        return new SubmissionResult(submission.getId(), verdict, passed, cases.size(), slowest, failedCase, failure);
    }

    @Transactional(readOnly = true)
    public List<SubmissionSummary> submissions(User user, String slug) {
        requireDeveloper(user);
        return submissionRepository.findTop20ByUserAndProblemOrderByCreatedAtDescIdDesc(user, find(user, slug)).stream()
                .map(s -> new SubmissionSummary(s.getId(), s.getLanguage(), s.getVerdict(), s.getPassedCount(),
                        s.getTotalCount(), s.getRuntimeMs(), s.getCreatedAt(), s.getCode()))
                .toList();
    }

    /* ---------- Codeforces ---------- */

    @Transactional(readOnly = true)
    public CodeforcesPage codeforcesProblems(User user, String tag, Integer minRating, Integer maxRating, int page) {
        requireDeveloper(user);

        List<CfProblem> all;
        try {
            all = codeforces.problems();
        } catch (CodeforcesException e) {
            throw new FeatureUnavailableException(e.getMessage());
        }

        String handle = user.getCodeforcesHandle();
        Set<String> solved = Set.of();
        String notice = null;
        if (handle != null) {
            try {
                solved = codeforces.solvedBy(handle);
            } catch (CodeforcesException e) {
                notice = "Could not load what " + handle + " has solved: " + e.getMessage();
            }
        }

        String wantedTag = tag == null || tag.isBlank() ? null : tag.trim().toLowerCase(Locale.ROOT);
        List<CfProblem> filtered = all.stream()
                .filter(problem -> wantedTag == null || problem.tags().contains(wantedTag))
                .filter(problem -> minRating == null || (problem.rating() != null && problem.rating() >= minRating))
                .filter(problem -> maxRating == null || (problem.rating() != null && problem.rating() <= maxRating))
                .toList();

        int totalPages = Math.max(1, (filtered.size() + CODEFORCES_PAGE_SIZE - 1) / CODEFORCES_PAGE_SIZE);
        int current = Math.min(Math.max(page, 0), totalPages - 1);
        Set<String> solvedIds = solved;

        List<CodeforcesProblem> content = filtered.stream()
                .skip((long) current * CODEFORCES_PAGE_SIZE)
                .limit(CODEFORCES_PAGE_SIZE)
                .map(problem -> new CodeforcesProblem(problem.id(), problem.name(), problem.rating(), problem.tags(),
                        problem.solvedCount(), problem.url(), solvedIds.contains(problem.id())))
                .toList();

        return new CodeforcesPage(content, current, totalPages, filtered.size(), handle, solved.size(), notice);
    }

    /** Links (or, with a blank handle, unlinks) the user's Codeforces account. */
    @Transactional
    public String setCodeforcesHandle(User current, String handle) {
        requireDeveloper(current);
        String value = handle == null || handle.isBlank() ? null : handle.trim();
        if (value != null && !codeforces.handleExists(value)) {
            throw new BadRequestException("Codeforces has no user called \"" + value + "\"");
        }
        User user = userRepository.findById(current.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        user.setCodeforcesHandle(value);
        userRepository.save(user);
        return value;
    }

    /* ---------- problem management (admins) ---------- */

    /** Every problem, drafts included. Unlike the Code Lab itself this does not need a developer account. */
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<AdminProblem> listForAdmin() {
        return problemRepository.findAllByOrderByIdAsc().stream()
                .map(problem -> new AdminProblem(problem.getId(), problem.getSlug(), problem.getTitle(),
                        problem.getDifficulty(), problem.getCategory(), problem.isPublished(),
                        testCaseRepository.findByProblemOrderByPositionAsc(problem).size()))
                .toList();
    }

    /** The whole problem, hidden tests included, in the same shape the create and update calls accept. */
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole('ADMIN')")
    public ProblemInput getForEdit(Long id) {
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
        return new ProblemInput(problem.getSlug(), problem.getTitle(), problem.getDifficulty(), problem.getCategory(),
                problem.tagList(), problem.getStatement(), problem.isPublished(),
                testCaseRepository.findByProblemOrderByPositionAsc(problem).stream()
                        .map(test -> new TestCaseInput(test.getInput(), test.getExpectedOutput(), test.isSample()))
                        .toList());
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public Problem createProblem(ProblemInput input) {
        if (problemRepository.existsBySlug(input.slug())) {
            throw new DuplicateResourceException("A problem with the slug \"" + input.slug() + "\" already exists");
        }
        return save(new Problem(), input);
    }

    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public Problem updateProblem(Long id, ProblemInput input) {
        Problem problem = problemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
        if (!problem.getSlug().equals(input.slug()) && problemRepository.existsBySlug(input.slug())) {
            throw new DuplicateResourceException("A problem with the slug \"" + input.slug() + "\" already exists");
        }
        testCaseRepository.deleteByProblem(problem);
        testCaseRepository.flush();
        return save(problem, input);
    }

    /** Also removes the problem's test cases and everyone's submissions to it. */
    @Transactional
    @PreAuthorize("hasRole('ADMIN')")
    public void deleteProblem(Long id) {
        problemRepository.delete(problemRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Problem not found")));
    }

    /** Shared by the admin API and the start-up seeder. */
    Problem save(Problem problem, ProblemInput input) {
        problem.setSlug(input.slug());
        problem.setTitle(input.title().trim());
        problem.setDifficulty(input.difficulty());
        problem.setCategory(input.category());
        problem.setTags(input.tags() == null ? null : String.join(",", input.tags()));
        problem.setStatement(input.statement());
        problem.setPublished(input.published());
        problem = problemRepository.save(problem);

        int position = 0;
        for (TestCaseInput test : input.tests()) {
            testCaseRepository.save(new ProblemTestCase(problem, position++, test.input(), test.output(), test.sample()));
        }
        return problem;
    }

    /* ---------- helpers ---------- */

    /** Output matches if it is the same once trailing spaces on each line and trailing blank lines are ignored. */
    static boolean sameOutput(String actual, String expected) {
        return normalise(actual).equals(normalise(expected));
    }

    private static List<String> normalise(String text) {
        List<String> lines = new ArrayList<>(Arrays.asList((text == null ? "" : text).replace("\r\n", "\n").split("\n", -1)));
        lines.replaceAll(String::stripTrailing);
        while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
            lines.remove(lines.size() - 1);
        }
        return lines;
    }

    static List<CodeLanguage> languagesFor(Problem problem) {
        return Arrays.stream(CodeLanguage.values())
                .filter(language -> language.isMachineLearning() == Problem.ML.equals(problem.getCategory()))
                .toList();
    }

    private static void requireLanguage(Problem problem, CodeLanguage language) {
        if (!languagesFor(problem).contains(language)) {
            throw new BadRequestException(language.label() + " cannot be used for this problem");
        }
    }

    private RunResult execute(CodeLanguage language, String code, String stdin) {
        if (!runner.isConfigured()) {
            throw new FeatureUnavailableException("Running code is not configured on this server");
        }
        try {
            RunResult result = runner.run(language, code, stdin);
            if (result.status() == RunResult.Status.JUDGE_ERROR) {
                throw new FeatureUnavailableException("The code runner had an internal problem. Please try again");
            }
            return result;
        } catch (CodeRunnerException e) {
            throw new FeatureUnavailableException(e.getMessage());
        }
    }

    private Problem find(User user, String slug) {
        return problemRepository.findBySlug(slug)
                .filter(problem -> problem.isPublished() || user.getRole().isAtLeast(Role.ADMIN))
                .orElseThrow(() -> new ResourceNotFoundException("Problem not found"));
    }

    private static ProblemSummary summary(Problem problem, Set<Long> solved, Set<Long> attempted) {
        String status = solved.contains(problem.getId()) ? "SOLVED"
                : attempted.contains(problem.getId()) ? "ATTEMPTED" : null;
        return new ProblemSummary(problem.getId(), problem.getSlug(), problem.getTitle(), problem.getDifficulty(),
                problem.getCategory(), problem.tagList(), status);
    }

    private static void requireDeveloper(User user) {
        if (user.getUserType() != UserType.DEVELOPER) {
            throw new UnauthorizedAccessException(
                    "The Code Lab is for developer accounts. You can switch your account type in Settings");
        }
    }

    /** A sliding window per user, held in memory: enough to stop one account from flooding the sandbox. */
    private void countRun(User user) {
        long now = System.currentTimeMillis();
        Deque<Long> times = recentRuns.computeIfAbsent(user.getId(), id -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() < now - RUN_WINDOW.toMillis()) {
                times.pollFirst();
            }
            if (times.size() >= RUNS_PER_WINDOW) {
                long waitSeconds = (times.peekFirst() + RUN_WINDOW.toMillis() - now) / 1000 + 1;
                throw new RateLimitedException("You are running code very often. Try again in " + waitSeconds + " seconds");
            }
            times.addLast(now);
        }
    }
}
