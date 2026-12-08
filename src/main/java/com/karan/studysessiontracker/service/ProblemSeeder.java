package com.karan.studysessiontracker.service;

import com.karan.studysessiontracker.dto.CodeLabDtos.ProblemInput;
import com.karan.studysessiontracker.entity.Problem;
import com.karan.studysessiontracker.repository.ProblemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Loads the starter problem set from codelab/problems.json at start-up.
 * Only problems whose slug is not in the database yet are added, so a starter problem that an
 * admin has edited is never overwritten. A starter problem that was deleted comes back on the
 * next start; to hide one for good, unpublish it instead.
 */
@Component
public class ProblemSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProblemSeeder.class);
    private static final String RESOURCE = "codelab/problems.json";

    private final ProblemRepository problemRepository;
    private final CodeLabService codeLabService;
    private final JsonMapper json;

    public ProblemSeeder(ProblemRepository problemRepository, CodeLabService codeLabService, JsonMapper json) {
        this.problemRepository = problemRepository;
        this.codeLabService = codeLabService;
        this.json = json;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) throws IOException {
        ClassPathResource resource = new ClassPathResource(RESOURCE);
        if (!resource.exists()) {
            return;
        }
        List<ProblemInput> problems;
        try (InputStream stream = resource.getInputStream()) {
            problems = json.readValue(stream, new TypeReference<>() {
            });
        }

        int added = 0;
        for (ProblemInput input : problems) {
            if (!problemRepository.existsBySlug(input.slug())) {
                codeLabService.save(new Problem(), input);
                added++;
            }
        }
        if (added > 0) {
            log.info("Added {} starter problem(s) to the Code Lab", added);
        }
    }
}
