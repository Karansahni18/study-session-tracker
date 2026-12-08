package com.karan.studysessiontracker;

import com.jayway.jsonpath.JsonPath;
import com.karan.studysessiontracker.entity.Role;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.entity.UserType;
import com.karan.studysessiontracker.integration.codeforces.CodeforcesClient;
import com.karan.studysessiontracker.integration.codeforces.CodeforcesClient.CfProblem;
import com.karan.studysessiontracker.integration.judge.CodeLanguage;
import com.karan.studysessiontracker.integration.judge.CodeRunner;
import com.karan.studysessiontracker.integration.judge.RunResult;
import com.karan.studysessiontracker.repository.ProblemRepository;
import com.karan.studysessiontracker.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The Code Lab over HTTP, with the sandbox and Codeforces replaced by scripted stand-ins. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CodeLabIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();
    private static final String CODE = "{\"language\":\"PYTHON\",\"code\":\"print(1)\"}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProblemRepository problemRepository;

    @MockitoBean
    private CodeRunner runner;

    @MockitoBean
    private CodeforcesClient codeforces;

    private String developer;

    @BeforeEach
    void setUp() throws Exception {
        when(runner.isConfigured()).thenReturn(true);
        developer = signUp("code_dev" + COUNTER.incrementAndGet(), UserType.DEVELOPER, Role.USER);
    }

    @Test
    void starterProblems_areLoaded_withSamplesButNoHiddenTests() throws Exception {
        assertTrue(problemRepository.count() >= 14, "the starter set should be seeded at start-up");

        mockMvc.perform(auth(get("/api/code/problems"), developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(greaterThanOrEqualTo(14)))
                .andExpect(jsonPath("$[0].slug").value("two-sum"))
                .andExpect(jsonPath("$[0].status").doesNotExist());

        mockMvc.perform(auth(get("/api/code/problems/two-sum"), developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statement").value(containsString("target")))
                .andExpect(jsonPath("$.samples.length()").value(2))
                .andExpect(jsonPath("$.samples[0].output").value("0 1\n"))
                .andExpect(jsonPath("$.hiddenTestCount").value(4))
                .andExpect(jsonPath("$.languages.length()").value(6))
                .andExpect(jsonPath("$.languages[0].starterCode").value(containsString("sys.stdin")));

        // Machine-learning problems run only in the NumPy environment.
        mockMvc.perform(auth(get("/api/code/problems/softmax"), developer))
                .andExpect(jsonPath("$.languages.length()").value(1))
                .andExpect(jsonPath("$.languages[0].id").value("PYTHON_ML"));
    }

    @Test
    void nonDevelopers_areKeptOut_onTheServer() throws Exception {
        String learner = signUp("code_learner" + COUNTER.incrementAndGet(), UserType.NON_DEVELOPER, Role.USER);

        mockMvc.perform(auth(get("/api/code/problems"), learner)).andExpect(status().isForbidden());
        mockMvc.perform(auth(post("/api/code/run"), learner).contentType(MediaType.APPLICATION_JSON).content(CODE))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/code/problems")).andExpect(status().isUnauthorized());
        verify(runner, never()).run(any(), anyString(), any());
    }

    @Test
    void submit_isAcceptedOnlyWhenEveryTestMatches_andMarksTheProblemSolved() throws Exception {
        // A "solution" that always prints the answer to the first sample: right once, then wrong.
        when(runner.run(eq(CodeLanguage.PYTHON), anyString(), anyString()))
                .thenReturn(new RunResult(RunResult.Status.OK, "0 1\n", "", 12, 3000));

        submit("two-sum").andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("WRONG_ANSWER"))
                .andExpect(jsonPath("$.passed").value(1))
                .andExpect(jsonPath("$.total").value(6))
                .andExpect(jsonPath("$.failedCase").value(2))
                // The second test is a sample, so its details may be shown.
                .andExpect(jsonPath("$.failure.expected").value("1 2\n"));

        mockMvc.perform(auth(get("/api/code/problems"), developer))
                .andExpect(jsonPath("$[0].status").value("ATTEMPTED"));

        // Now a program that echoes back exactly what each test expects.
        when(runner.run(eq(CodeLanguage.PYTHON), anyString(), anyString())).thenAnswer(invocation ->
                new RunResult(RunResult.Status.OK, "5\n", "", 20, 3000));
        submit("climbing-stairs").andExpect(jsonPath("$.verdict").value("WRONG_ANSWER"));

        when(runner.run(eq(CodeLanguage.PYTHON), anyString(), eq("3\n")))
                .thenReturn(new RunResult(RunResult.Status.OK, "3  \n\n", "", 20, 3000));
        mockMvc.perform(auth(post("/api/code/problems/climbing-stairs/run"), developer)
                        .contentType(MediaType.APPLICATION_JSON).content(CODE))
                .andExpect(status().isOk())
                // Trailing spaces and blank lines do not make an answer wrong...
                .andExpect(jsonPath("$[0].passed").value(true))
                // ...but the second sample expects 8 and this program printed 5.
                .andExpect(jsonPath("$[1].passed").value(false))
                .andExpect(jsonPath("$[1].expected").value("8\n"))
                .andExpect(jsonPath("$[1].run.stdout").value("5\n"));

        mockMvc.perform(auth(get("/api/code/problems/two-sum/submissions"), developer))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].verdict").value("WRONG_ANSWER"))
                .andExpect(jsonPath("$[0].code").value("print(1)"));
    }

    @Test
    void aFailureOnAHiddenTest_doesNotRevealItsInputOrExpectedOutput() throws Exception {
        // Passes both samples of climbing-stairs ("3" -> 3, "5" -> 8), then crashes on the first hidden test.
        when(runner.run(any(), anyString(), anyString()))
                .thenReturn(new RunResult(RunResult.Status.RUNTIME_ERROR, "", "IndexError: list index out of range", 5, 3000));
        when(runner.run(any(), anyString(), eq("3\n"))).thenReturn(new RunResult(RunResult.Status.OK, "3\n", "", 5, 3000));
        when(runner.run(any(), anyString(), eq("5\n"))).thenReturn(new RunResult(RunResult.Status.OK, "8\n", "", 5, 3000));

        submit("climbing-stairs").andExpect(status().isOk())
                .andExpect(jsonPath("$.verdict").value("RUNTIME_ERROR"))
                .andExpect(jsonPath("$.passed").value(2))
                .andExpect(jsonPath("$.failedCase").value(3))
                .andExpect(jsonPath("$.failure.input").doesNotExist())
                .andExpect(jsonPath("$.failure.expected").doesNotExist())
                .andExpect(jsonPath("$.failure.run.errorOutput").value(containsString("IndexError")));
    }

    @Test
    void anAcceptedSubmission_countsTowardsProgress() throws Exception {
        when(runner.run(any(), anyString(), anyString())).thenAnswer(invocation -> {
            String input = invocation.getArgument(2);
            String word = input.strip();
            boolean valid = word.equals("([]{})") || word.equals("((()))[]{}{[()]}") || word.length() == 5000 && balanced(word);
            return new RunResult(RunResult.Status.OK, valid ? "YES\n" : "NO\n", "", 30, 3000);
        });

        submit("valid-brackets").andExpect(jsonPath("$.verdict").value("ACCEPTED"))
                .andExpect(jsonPath("$.passed").value(8))
                .andExpect(jsonPath("$.failedCase").doesNotExist());

        mockMvc.perform(auth(get("/api/code/progress"), developer))
                .andExpect(jsonPath("$.solved").value(1))
                .andExpect(jsonPath("$.easySolved").value(1));
    }

    @Test
    void wrongLanguage_oversizedCode_andUnknownProblem_areRejected() throws Exception {
        mockMvc.perform(auth(post("/api/code/problems/softmax/submit"), developer)
                        .contentType(MediaType.APPLICATION_JSON).content(CODE))
                .andExpect(status().isBadRequest());

        mockMvc.perform(auth(post("/api/code/run"), developer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"language\":\"PYTHON\",\"code\":\"" + "x".repeat(64_001) + "\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(auth(get("/api/code/problems/no-such-problem"), developer)).andExpect(status().isNotFound());
        verify(runner, never()).run(any(), anyString(), any());
    }

    @Test
    void runningTooOften_isRateLimitedPerUser() throws Exception {
        when(runner.run(any(), anyString(), any())).thenReturn(new RunResult(RunResult.Status.OK, "1\n", "", 5, 3000));

        for (int i = 0; i < 30; i++) {
            mockMvc.perform(auth(post("/api/code/run"), developer).contentType(MediaType.APPLICATION_JSON).content(CODE))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(auth(post("/api/code/run"), developer).contentType(MediaType.APPLICATION_JSON).content(CODE))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void onlyAdmins_canManageProblems_andDraftsAreHiddenFromUsers() throws Exception {
        String admin = signUp("code_admin" + COUNTER.incrementAndGet(), UserType.DEVELOPER, Role.ADMIN);
        String body = """
                {"slug":"draft-problem","title":"Draft","difficulty":"EASY","category":"DSA","tags":["demo"],
                 "statement":"Print 1.","published":false,"tests":[{"input":"","output":"1\\n","sample":true}]}""";

        mockMvc.perform(auth(post("/api/admin/problems"), developer).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(auth(post("/api/admin/problems"), admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(auth(post("/api/admin/problems"), admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        mockMvc.perform(auth(get("/api/code/problems/draft-problem"), developer)).andExpect(status().isNotFound());
        mockMvc.perform(auth(get("/api/code/problems/draft-problem"), admin)).andExpect(status().isOk());

        Long id = problemRepository.findBySlug("draft-problem").orElseThrow().getId();
        mockMvc.perform(auth(put("/api/admin/problems/" + id), admin).contentType(MediaType.APPLICATION_JSON)
                        .content(body.replace("\"published\":false", "\"published\":true")))
                .andExpect(status().isOk());
        mockMvc.perform(auth(get("/api/code/problems/draft-problem"), developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.samples.length()").value(1));

        mockMvc.perform(auth(delete("/api/admin/problems/" + id), admin)).andExpect(status().isNoContent());
        mockMvc.perform(auth(get("/api/code/problems/draft-problem"), admin)).andExpect(status().isNotFound());
    }

    @Test
    void codeforcesList_filtersByTagAndRating_andMarksWhatTheLinkedHandleSolved() throws Exception {
        when(codeforces.problems()).thenReturn(List.of(
                new CfProblem("1A", "Theatre Square", 1000, List.of("math"), 900, "https://codeforces.com/problemset/problem/1/A"),
                new CfProblem("4A", "Watermelon", 800, List.of("brute force", "math"), 2000, "https://codeforces.com/problemset/problem/4/A"),
                new CfProblem("9Z", "Hard Graphs", 2400, List.of("graphs"), 10, "https://codeforces.com/problemset/problem/9/Z")));
        when(codeforces.handleExists("tourist")).thenReturn(true);
        when(codeforces.handleExists("nobody_here")).thenReturn(false);
        when(codeforces.solvedBy("tourist")).thenReturn(Set.of("4A"));

        mockMvc.perform(auth(get("/api/code/codeforces/problems").param("tag", "math").param("maxRating", "900"), developer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value("4A"))
                .andExpect(jsonPath("$.content[0].solved").value(false))
                .andExpect(jsonPath("$.handle").doesNotExist());

        mockMvc.perform(auth(put("/api/code/codeforces/handle"), developer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"handle\":\"nobody_here\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(auth(put("/api/code/codeforces/handle"), developer).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"handle\":\"tourist\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(auth(get("/api/code/codeforces/problems"), developer))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.handle").value("tourist"))
                .andExpect(jsonPath("$.solvedByYou").value(1))
                .andExpect(jsonPath("$.content[1].solved").value(true));
    }

    private static boolean balanced(String word) {
        java.util.ArrayDeque<Character> stack = new java.util.ArrayDeque<>();
        for (char c : word.toCharArray()) {
            if ("([{".indexOf(c) >= 0) {
                stack.push(c);
            } else if (stack.isEmpty() || "([{".indexOf(stack.pop()) != ")]}".indexOf(c)) {
                return false;
            }
        }
        return stack.isEmpty();
    }

    private ResultActions submit(String slug) throws Exception {
        return mockMvc.perform(auth(post("/api/code/problems/" + slug + "/submit"), developer)
                .contentType(MediaType.APPLICATION_JSON).content(CODE));
    }

    private String signUp(String username, UserType type, Role role) throws Exception {
        String response = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"email\":\"" + username
                                + "@example.com\",\"password\":\"correct-horse-battery\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        User user = userRepository.findByUsername(username).orElseThrow();
        user.setUserType(type);
        user.setRole(role);
        userRepository.save(user);
        assertEquals(type, userRepository.findByUsername(username).orElseThrow().getUserType());
        return JsonPath.read(response, "$.token");
    }

    private static MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String bearer) {
        return request.header("Authorization", "Bearer " + bearer);
    }
}
