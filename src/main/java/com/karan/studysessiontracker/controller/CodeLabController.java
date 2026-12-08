package com.karan.studysessiontracker.controller;

import com.karan.studysessiontracker.dto.CodeLabDtos.AdminProblem;
import com.karan.studysessiontracker.dto.CodeLabDtos.CodeRequest;
import com.karan.studysessiontracker.dto.CodeLabDtos.CodeforcesPage;
import com.karan.studysessiontracker.dto.CodeLabDtos.HandleRequest;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemDetail;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemInput;
import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemSummary;
import com.karan.studysessiontracker.dto.CodeLabDtos.Progress;
import com.karan.studysessiontracker.dto.CodeLabDtos.RunOutput;
import com.karan.studysessiontracker.dto.CodeLabDtos.SampleResult;
import com.karan.studysessiontracker.dto.CodeLabDtos.SubmissionResult;
import com.karan.studysessiontracker.dto.CodeLabDtos.SubmissionSummary;
import com.karan.studysessiontracker.dto.response.MessageResponse;
import com.karan.studysessiontracker.entity.Problem;
import com.karan.studysessiontracker.entity.User;
import com.karan.studysessiontracker.security.CurrentUser;
import com.karan.studysessiontracker.service.CodeLabService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The Code Lab. Everything under /api/code needs a developer account; /api/admin/problems needs an admin. */
@RestController
public class CodeLabController {

    private final CodeLabService codeLabService;

    public CodeLabController(CodeLabService codeLabService) {
        this.codeLabService = codeLabService;
    }

    @GetMapping("/api/code/problems")
    public ResponseEntity<List<ProblemSummary>> problems(@CurrentUser User user) {
        return ResponseEntity.ok(codeLabService.listProblems(user));
    }

    @GetMapping("/api/code/progress")
    public ResponseEntity<Progress> progress(@CurrentUser User user) {
        return ResponseEntity.ok(codeLabService.progress(user));
    }

    @GetMapping("/api/code/problems/{slug}")
    public ResponseEntity<ProblemDetail> problem(@CurrentUser User user, @PathVariable String slug) {
        return ResponseEntity.ok(codeLabService.getProblem(user, slug));
    }

    /** Run once with your own input. */
    @PostMapping("/api/code/run")
    public ResponseEntity<RunOutput> run(@CurrentUser User user, @Valid @RequestBody CodeRequest request) {
        return ResponseEntity.ok(codeLabService.run(user, request));
    }

    /** Run against the problem's sample tests. */
    @PostMapping("/api/code/problems/{slug}/run")
    public ResponseEntity<List<SampleResult>> runSamples(@CurrentUser User user, @PathVariable String slug,
                                                         @Valid @RequestBody CodeRequest request) {
        return ResponseEntity.ok(codeLabService.runSamples(user, slug, request));
    }

    /** Judge against all tests, including the hidden ones. */
    @PostMapping("/api/code/problems/{slug}/submit")
    public ResponseEntity<SubmissionResult> submit(@CurrentUser User user, @PathVariable String slug,
                                                   @Valid @RequestBody CodeRequest request) {
        return ResponseEntity.ok(codeLabService.submit(user, slug, request));
    }

    @GetMapping("/api/code/problems/{slug}/submissions")
    public ResponseEntity<List<SubmissionSummary>> submissions(@CurrentUser User user, @PathVariable String slug) {
        return ResponseEntity.ok(codeLabService.submissions(user, slug));
    }

    @GetMapping("/api/code/codeforces/problems")
    public ResponseEntity<CodeforcesPage> codeforcesProblems(
            @CurrentUser User user,
            @RequestParam(required = false) String tag,
            @RequestParam(required = false) Integer minRating,
            @RequestParam(required = false) Integer maxRating,
            @RequestParam(defaultValue = "0") int page) {
        return ResponseEntity.ok(codeLabService.codeforcesProblems(user, tag, minRating, maxRating, page));
    }

    @PutMapping("/api/code/codeforces/handle")
    public ResponseEntity<MessageResponse> setHandle(@CurrentUser User user, @Valid @RequestBody HandleRequest request) {
        String handle = codeLabService.setCodeforcesHandle(user, request.handle());
        return ResponseEntity.ok(new MessageResponse(handle == null ? "Codeforces account unlinked" : "Linked to " + handle));
    }

    @GetMapping("/api/admin/problems")
    public ResponseEntity<List<AdminProblem>> adminProblems() {
        return ResponseEntity.ok(codeLabService.listForAdmin());
    }

    /** The full problem with every test, for the edit form. */
    @GetMapping("/api/admin/problems/{id}")
    public ResponseEntity<ProblemInput> adminProblem(@PathVariable Long id) {
        return ResponseEntity.ok(codeLabService.getForEdit(id));
    }

    @PostMapping("/api/admin/problems")
    public ResponseEntity<MessageResponse> createProblem(@Valid @RequestBody ProblemInput input) {
        Problem problem = codeLabService.createProblem(input);
        return ResponseEntity.ok(new MessageResponse("Created problem #" + problem.getId()));
    }

    @PutMapping("/api/admin/problems/{id}")
    public ResponseEntity<MessageResponse> updateProblem(@PathVariable Long id, @Valid @RequestBody ProblemInput input) {
        codeLabService.updateProblem(id, input);
        return ResponseEntity.ok(new MessageResponse("Problem updated"));
    }

    @DeleteMapping("/api/admin/problems/{id}")
    public ResponseEntity<Void> deleteProblem(@PathVariable Long id) {
        codeLabService.deleteProblem(id);
        return ResponseEntity.noContent().build();
    }
}
