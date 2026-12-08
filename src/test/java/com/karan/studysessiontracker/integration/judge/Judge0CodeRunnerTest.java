package com.karan.studysessiontracker.integration.judge;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real HTTP client against a tiny local server that answers like Judge0. */
class Judge0CodeRunnerTest {

    private final JsonMapper json = JsonMapper.builder().build();

    private HttpServer general;
    private HttpServer machineLearning;
    private volatile String lastBody;
    private volatile String lastQuery;
    private volatile String lastServer;
    private volatile String lastAuthToken;
    private volatile int status = 201;
    private volatile String response = "{}";

    @BeforeEach
    void startServers() throws IOException {
        general = server("general");
        machineLearning = server("ml");
    }

    private HttpServer server(String name) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/submissions", exchange -> {
            lastServer = name;
            lastQuery = exchange.getRequestURI().getQuery();
            lastAuthToken = exchange.getRequestHeaders().getFirst("X-Auth-Token");
            lastBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        return server;
    }

    @AfterEach
    void stopServers() {
        general.stop(0);
        machineLearning.stop(0);
    }

    private Judge0CodeRunner runner(String apiKey) {
        return new Judge0CodeRunner(
                "http://127.0.0.1:" + general.getAddress().getPort() + "/",
                "http://127.0.0.1:" + machineLearning.getAddress().getPort(),
                apiKey,
                Map.of(CodeLanguage.PYTHON, 100, CodeLanguage.PYTHON_ML, 31, CodeLanguage.CPP, 105),
                json);
    }

    private static String b64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void run_sendsBase64SourceAndInput_andDecodesTheResult() {
        response = "{\"stdout\":\"" + b64("héllo\n") + "\",\"stderr\":null,\"compile_output\":null,"
                + "\"time\":\"0.042\",\"memory\":3472,\"status\":{\"id\":3,\"description\":\"Accepted\"}}";

        RunResult result = runner("").run(CodeLanguage.PYTHON, "print('héllo')", "2 3");

        assertEquals(RunResult.Status.OK, result.status());
        assertEquals("héllo\n", result.stdout());
        assertEquals(42, result.timeMs());
        assertEquals(3472, result.memoryKb());

        assertEquals("general", lastServer);
        assertEquals("base64_encoded=true&wait=true", lastQuery);
        assertEquals(null, lastAuthToken);
        JsonNode sent = json.readTree(lastBody);
        assertEquals(100, sent.path("language_id").asInt());
        assertEquals(b64("print('héllo')"), sent.path("source_code").asString());
        assertEquals(b64("2 3"), sent.path("stdin").asString());
        assertEquals(Judge0CodeRunner.CPU_SECONDS, sent.path("cpu_time_limit").asInt());
    }

    @Test
    void machineLearningCode_goesToTheSecondServer_andAKeyIsSentWhenConfigured() {
        response = "{\"stdout\":\"" + b64("1\n") + "\",\"status\":{\"id\":3}}";

        runner("secret").run(CodeLanguage.PYTHON_ML, "import numpy", null);

        assertEquals("ml", lastServer);
        assertEquals("secret", lastAuthToken);
        assertEquals(31, json.readTree(lastBody).path("language_id").asInt());
    }

    @Test
    void statuses_areMappedToWhatWentWrong() {
        Judge0CodeRunner runner = runner("");

        response = "{\"compile_output\":\"" + b64("main.cpp:3: error: expected ';'") + "\",\"status\":{\"id\":6}}";
        RunResult compile = runner.run(CodeLanguage.CPP, "int main(){", "");
        assertEquals(RunResult.Status.COMPILE_ERROR, compile.status());
        assertTrue(compile.errorOutput().contains("expected ';'"));

        response = "{\"stderr\":\"" + b64("ZeroDivisionError: division by zero") + "\",\"status\":{\"id\":11}}";
        RunResult crash = runner.run(CodeLanguage.PYTHON, "1/0", "");
        assertEquals(RunResult.Status.RUNTIME_ERROR, crash.status());
        assertTrue(crash.errorOutput().contains("ZeroDivisionError"));

        response = "{\"status\":{\"id\":5},\"time\":\"5.01\"}";
        assertEquals(RunResult.Status.TIME_LIMIT, runner.run(CodeLanguage.PYTHON, "while True: pass", "").status());

        response = "{\"status\":{\"id\":13},\"message\":\"" + b64("sandbox failure") + "\"}";
        assertEquals(RunResult.Status.JUDGE_ERROR, runner.run(CodeLanguage.PYTHON, "print(1)", "").status());
    }

    @Test
    void rateLimitAndServerErrors_becomeMessagesForTheUser() {
        status = 429;
        CodeRunnerException limited = assertThrows(CodeRunnerException.class,
                () -> runner("").run(CodeLanguage.PYTHON, "print(1)", ""));
        assertTrue(limited.getMessage().contains("rate limit"));

        status = 500;
        response = "boom";
        assertThrows(CodeRunnerException.class, () -> runner("").run(CodeLanguage.PYTHON, "print(1)", ""));
    }
}
