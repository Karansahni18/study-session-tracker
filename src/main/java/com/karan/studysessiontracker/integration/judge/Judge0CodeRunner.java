package com.karan.studysessiontracker.integration.judge;

import com.karan.studysessiontracker.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

/**
 * Runs code on a Judge0 server (https://judge0.com), an open-source sandbox. By default this is
 * Judge0's public instance, which needs no key; a self-hosted or paid instance is a matter of
 * changing JUDGE0_URL (and JUDGE0_API_KEY).
 * <p>
 * Machine-learning problems go to a second instance ("Extra CE") whose Python has NumPy installed.
 */
@Component
public class Judge0CodeRunner implements CodeRunner {

    private static final Logger log = LoggerFactory.getLogger(Judge0CodeRunner.class);

    /** Judge0's status ids. 3 means the program ran and exited normally. */
    private static final int STATUS_OK = 3;
    private static final int STATUS_TIME_LIMIT = 5;
    private static final int STATUS_COMPILE_ERROR = 6;
    private static final int STATUS_INTERNAL_ERROR = 13;

    static final int CPU_SECONDS = 5;
    static final int MEMORY_KB = 256_000;

    private final String url;
    private final String mlUrl;
    private final String apiKey;
    private final Map<CodeLanguage, Integer> languageIds;
    private final JsonMapper json;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    public Judge0CodeRunner(AppProperties properties, JsonMapper json) {
        this(properties.judge().url(), properties.judge().mlUrl(), properties.judge().apiKey(),
                Map.of(
                        CodeLanguage.PYTHON, properties.judge().pythonId(),
                        CodeLanguage.JAVA, properties.judge().javaId(),
                        CodeLanguage.CPP, properties.judge().cppId(),
                        CodeLanguage.JAVASCRIPT, properties.judge().javascriptId(),
                        CodeLanguage.C, properties.judge().cId(),
                        CodeLanguage.GO, properties.judge().goId(),
                        CodeLanguage.PYTHON_ML, properties.judge().pythonMlId()),
                json);
    }

    public Judge0CodeRunner(String url, String mlUrl, String apiKey,
                            Map<CodeLanguage, Integer> languageIds, JsonMapper json) {
        this.url = url.replaceAll("/+$", "");
        this.mlUrl = mlUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.languageIds = languageIds;
        this.json = json;
    }

    @Override
    public boolean isConfigured() {
        return !url.isBlank();
    }

    @Override
    public RunResult run(CodeLanguage language, String source, String stdin) {
        String base = language.isMachineLearning() ? mlUrl : url;
        if (base.isBlank()) {
            throw new CodeRunnerException("Running code is not configured on this server");
        }

        ObjectNode body = json.createObjectNode();
        body.put("language_id", languageIds.get(language));
        body.put("source_code", encode(source));
        body.put("stdin", encode(stdin == null ? "" : stdin));
        body.put("cpu_time_limit", CPU_SECONDS);
        body.put("memory_limit", MEMORY_KB);

        // wait=true makes Judge0 answer only when the program has finished, so there is nothing to poll.
        HttpRequest.Builder request = HttpRequest.newBuilder(
                        URI.create(base + "/submissions?base64_encoded=true&wait=true"))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));

        if (!apiKey.isBlank()) {
            // Self-hosted instances check X-Auth-Token; the RapidAPI-hosted one checks the other two.
            request.header("X-Auth-Token", apiKey);
            request.header("X-RapidAPI-Key", apiKey);
            request.header("X-RapidAPI-Host", URI.create(base).getHost());
        }

        HttpResponse<String> response;
        try {
            response = http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new CodeRunnerException("Could not reach the code runner. Please try again", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CodeRunnerException("Running the code was interrupted", e);
        }

        if (response.statusCode() == 429) {
            throw new CodeRunnerException("The code runner is at its rate limit. Wait a minute and try again");
        }
        if (response.statusCode() / 100 != 2) {
            log.warn("Judge0 answered {}: {}", response.statusCode(),
                    response.body().substring(0, Math.min(300, response.body().length())));
            throw new CodeRunnerException("The code runner returned an error (" + response.statusCode() + ")");
        }
        return parse(response.body());
    }

    RunResult parse(String payload) {
        JsonNode node;
        try {
            node = json.readTree(payload);
        } catch (JacksonException e) {
            throw new CodeRunnerException("The code runner sent an unreadable answer", e);
        }

        int statusId = node.path("status").path("id").asInt(STATUS_INTERNAL_ERROR);
        String stdout = decode(node.path("stdout"));
        String compileOutput = decode(node.path("compile_output"));
        String stderr = decode(node.path("stderr"));
        String message = decode(node.path("message"));

        RunResult.Status status;
        String errorOutput;
        if (statusId == STATUS_OK) {
            status = RunResult.Status.OK;
            errorOutput = stderr;
        } else if (statusId == STATUS_COMPILE_ERROR) {
            status = RunResult.Status.COMPILE_ERROR;
            errorOutput = compileOutput;
        } else if (statusId == STATUS_TIME_LIMIT) {
            status = RunResult.Status.TIME_LIMIT;
            errorOutput = "The program did not finish within " + CPU_SECONDS + " seconds.";
        } else if (statusId >= STATUS_INTERNAL_ERROR) {
            status = RunResult.Status.JUDGE_ERROR;
            errorOutput = message;
        } else {
            status = RunResult.Status.RUNTIME_ERROR;
            errorOutput = stderr.isBlank() ? message : stderr;
        }

        double seconds = node.path("time").asDouble(-1);
        JsonNode memory = node.path("memory");
        return new RunResult(status, stdout, errorOutput,
                seconds < 0 ? null : (int) Math.round(seconds * 1000),
                memory.isNumber() ? memory.asInt() : null);
    }

    private static String encode(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Judge0 wraps its base64 at 76 characters, so the line breaks are removed before decoding. */
    private static String decode(JsonNode node) {
        if (!node.isString()) {
            return "";
        }
        try {
            return new String(Base64.getMimeDecoder().decode(node.asString()), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return node.asString();
        }
    }
}
