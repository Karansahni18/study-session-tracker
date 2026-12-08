package com.karan.studysessiontracker.integration.codeforces;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads the public Codeforces API (https://codeforces.com/apiHelp). It offers problem lists and a
 * user's submission history, but no problem statements and no way to submit, so the Code Lab
 * links out to Codeforces for the problems themselves.
 * <p>
 * Answers are cached in memory: Codeforces asks clients to stay under one request every two seconds.
 */
@Component
public class CodeforcesClient {

    private static final Logger log = LoggerFactory.getLogger(CodeforcesClient.class);
    private static final String BASE = "https://codeforces.com/api";

    static final Duration PROBLEMS_TTL = Duration.ofHours(12);
    static final Duration SOLVED_TTL = Duration.ofMinutes(10);

    /** @param id contest id plus index, e.g. "1520A"; unique within Codeforces */
    public record CfProblem(String id, String name, Integer rating, List<String> tags, int solvedCount, String url) {
    }

    private record Cached<T>(T value, Instant fetchedAt) {
        boolean isFresh(Duration ttl) {
            return fetchedAt.plus(ttl).isAfter(Instant.now());
        }
    }

    private final RestClient restClient = RestClient.create();
    private volatile Cached<List<CfProblem>> problems;
    private final Map<String, Cached<Set<String>>> solvedByHandle = new ConcurrentHashMap<>();

    /** Every problem in the Codeforces problem set, newest first. */
    public List<CfProblem> problems() {
        Cached<List<CfProblem>> cached = problems;
        if (cached != null && cached.isFresh(PROBLEMS_TTL)) {
            return cached.value();
        }
        synchronized (this) {
            if (problems != null && problems.isFresh(PROBLEMS_TTL)) {
                return problems.value();
            }
            try {
                JsonNode result = call("/problemset.problems");
                Map<String, Integer> solvedCounts = new ConcurrentHashMap<>();
                for (JsonNode stat : result.path("problemStatistics")) {
                    solvedCounts.put(stat.path("contestId").asInt() + stat.path("index").asString(""),
                            stat.path("solvedCount").asInt());
                }

                List<CfProblem> list = new ArrayList<>();
                for (JsonNode node : result.path("problems")) {
                    int contestId = node.path("contestId").asInt();
                    String index = node.path("index").asString("");
                    String id = contestId + index;

                    List<String> tags = new ArrayList<>();
                    node.path("tags").forEach(tag -> tags.add(tag.asString("")));

                    list.add(new CfProblem(id, node.path("name").asString(""),
                            node.path("rating").isNumber() ? node.path("rating").asInt() : null,
                            tags, solvedCounts.getOrDefault(id, 0),
                            "https://codeforces.com/problemset/problem/" + contestId + "/" + index));
                }
                problems = new Cached<>(List.copyOf(list), Instant.now());
                return problems.value();
            } catch (CodeforcesException e) {
                // A stale list is more useful than no list.
                if (problems != null) {
                    return problems.value();
                }
                throw e;
            }
        }
    }

    /** Ids of the problems the given handle has had accepted. */
    public Set<String> solvedBy(String handle) {
        String key = handle.toLowerCase();
        Cached<Set<String>> cached = solvedByHandle.get(key);
        if (cached != null && cached.isFresh(SOLVED_TTL)) {
            return cached.value();
        }

        JsonNode result = call("/user.status?handle={handle}&from=1&count=10000", handle);
        Set<String> solved = new HashSet<>();
        for (JsonNode submission : result) {
            if ("OK".equals(submission.path("verdict").asString(""))) {
                JsonNode problem = submission.path("problem");
                solved.add(problem.path("contestId").asInt() + problem.path("index").asString(""));
            }
        }
        solvedByHandle.put(key, new Cached<>(Set.copyOf(solved), Instant.now()));
        return solved;
    }

    /** @return true if a Codeforces account with this handle exists */
    public boolean handleExists(String handle) {
        try {
            call("/user.info?handles={handle}", handle);
            return true;
        } catch (CodeforcesException e) {
            return false;
        }
    }

    private JsonNode call(String path, Object... variables) {
        JsonNode body;
        try {
            body = restClient.get().uri(BASE + path, variables).retrieve().body(JsonNode.class);
        } catch (RestClientException e) {
            log.warn("Codeforces request failed: {}", e.getMessage());
            throw new CodeforcesException("Codeforces could not be reached right now", e);
        }
        if (body == null || !"OK".equals(body.path("status").asString(""))) {
            throw new CodeforcesException(body == null ? "Codeforces sent an empty answer"
                    : body.path("comment").asString("Codeforces refused the request"), null);
        }
        return body.path("result");
    }

    /** The message is written for the end user. */
    public static class CodeforcesException extends RuntimeException {
        public CodeforcesException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
