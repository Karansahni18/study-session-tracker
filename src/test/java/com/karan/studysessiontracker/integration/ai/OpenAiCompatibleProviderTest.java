package com.karan.studysessiontracker.integration.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs the real HTTP client against a tiny local server that answers like an OpenAI-compatible API. */
class OpenAiCompatibleProviderTest {

    private static final String STREAMED_HELLO =
            "data: {\"choices\":[{\"delta\":{\"content\":\"Hello\"}}]}\n\ndata: [DONE]\n\n";

    private final JsonMapper json = JsonMapper.builder().build();

    /** The model named in each request the server received, in order. */
    private final List<String> requestedModels = new CopyOnWriteArrayList<>();
    private volatile String lastRequestBody;
    private volatile String lastAuthorization;

    private HttpServer server;
    private volatile int status = 200;
    private volatile String responseBody = "";
    /** Models the server answers 503 ("busy") for, every time. */
    private volatile Set<String> busyModels = Set.of();
    /** Models the server never answers at all. */
    private volatile Set<String> silentModels = Set.of();
    /** The server answers 503 this many times, to any model, before behaving normally. */
    private volatile int busyAnswersFirst = 0;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/v1/chat/completions", exchange -> {
            lastRequestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastAuthorization = exchange.getRequestHeaders().getFirst("Authorization");
            String requested = json.readTree(lastRequestBody).path("model").asString();
            requestedModels.add(requested);

            if (silentModels.contains(requested)) {
                try {
                    Thread.sleep(3_000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                exchange.close();
                return;
            }

            boolean busy = busyModels.contains(requested) || busyAnswersFirst > 0;
            if (busyAnswersFirst > 0) {
                busyAnswersFirst--;
            }
            byte[] bytes = (busy ? "{\"error\":{\"status\":\"UNAVAILABLE\"}}" : responseBody).getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(busy ? 503 : status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    private OpenAiCompatibleProvider provider(String apiKey, String fallbackModel) {
        return new OpenAiCompatibleProvider("http://127.0.0.1:" + server.getAddress().getPort() + "/v1/",
                apiKey, "main-model", fallbackModel, Duration.ofSeconds(1), json);
    }

    private OpenAiCompatibleProvider provider() {
        return provider("secret-key", "");
    }

    @Test
    void streamChat_deliversTextPiecesInOrder_andSendsTheConversation() {
        responseBody = """
                data: {"choices":[{"delta":{"role":"assistant"}}]}

                data: {"choices":[{"delta":{"content":"Hello"}}]}

                : keep-alive comment
                data: {"choices":[{"delta":{"content":", world"}}]}

                data: [DONE]

                data: {"choices":[{"delta":{"content":"ignored after done"}}]}
                """;
        List<String> pieces = new ArrayList<>();

        provider().streamChat(List.of(ChatMessage.system("Be brief"), ChatMessage.user("Say hello")), pieces::add);

        assertEquals(List.of("Hello", ", world"), pieces);
        assertEquals("Bearer secret-key", lastAuthorization);

        JsonNode sent = json.readTree(lastRequestBody);
        assertEquals("main-model", sent.path("model").asString());
        assertTrue(sent.path("stream").asBoolean());
        assertEquals("system", sent.path("messages").path(0).path("role").asString());
        assertEquals("Say hello", sent.path("messages").path(1).path("content").asString());
    }

    @Test
    void completeJson_returnsTheMessageContent_andAsksForJson() {
        responseBody = "{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"{\\\"ok\\\":true}\"}}]}";

        String reply = provider().completeJson(List.of(ChatMessage.user("Give me JSON")));

        assertEquals("{\"ok\":true}", reply);
        JsonNode sent = json.readTree(lastRequestBody);
        assertFalse(sent.path("stream").asBoolean());
        assertEquals("json_object", sent.path("response_format").path("type").asString());
    }

    @Test
    void rateLimitAndBadKey_becomeMessagesTheUserCanActOn_withoutTryingTheFallback() {
        status = 429;
        responseBody = "{\"error\":{\"message\":\"quota\"}}";
        AiProviderException limited = assertThrows(AiProviderException.class,
                () -> provider("secret-key", "spare-model").streamChat(List.of(ChatMessage.user("hi")), piece -> { }));
        assertTrue(limited.getMessage().contains("rate limit"));

        status = 401;
        AiProviderException rejected = assertThrows(AiProviderException.class,
                () -> provider("secret-key", "spare-model").completeJson(List.of(ChatMessage.user("hi"))));
        assertTrue(rejected.getMessage().contains("API key"));

        assertEquals(List.of("main-model", "main-model"), requestedModels);
    }

    @Test
    void aBrieflyBusyModel_isRetried_andTheReplyArrivesOnce() {
        busyAnswersFirst = 1;
        responseBody = STREAMED_HELLO;
        List<String> pieces = new ArrayList<>();

        provider().streamChat(List.of(ChatMessage.user("hi")), pieces::add);

        assertEquals(List.of("Hello"), pieces);
        assertEquals(List.of("main-model", "main-model"), requestedModels);
    }

    @Test
    void aModelThatStaysBusy_handsOverToTheFallbackModel() {
        busyModels = Set.of("main-model");
        responseBody = STREAMED_HELLO;
        List<String> pieces = new ArrayList<>();

        OpenAiCompatibleProvider provider = provider("secret-key", "spare-model");
        provider.streamChat(List.of(ChatMessage.user("hi")), pieces::add);

        assertEquals(List.of("Hello"), pieces);
        assertEquals(List.of("main-model", "main-model", "spare-model"), requestedModels);

        // The next question does not wait on the busy model again: it goes straight to the fallback.
        provider.streamChat(List.of(ChatMessage.user("again")), pieces::add);

        assertEquals(List.of("Hello", "Hello"), pieces);
        assertEquals(List.of("main-model", "main-model", "spare-model", "spare-model"), requestedModels);
    }

    @Test
    void aModelThatNeverAnswers_handsOverToTheFallbackModel() {
        silentModels = Set.of("main-model");
        responseBody = STREAMED_HELLO;
        List<String> pieces = new ArrayList<>();

        provider("secret-key", "spare-model").streamChat(List.of(ChatMessage.user("hi")), pieces::add);

        assertEquals(List.of("Hello"), pieces);
        assertEquals(List.of("main-model", "spare-model"), requestedModels);
    }

    @Test
    void whenEveryModelIsBusy_theUserGetsAClearMessage() {
        busyModels = Set.of("main-model", "spare-model");

        AiProviderException busy = assertThrows(AiProviderException.class,
                () -> provider("secret-key", "spare-model").completeJson(List.of(ChatMessage.user("hi"))));

        assertTrue(busy.getMessage().contains("busy"));
        assertEquals(List.of("main-model", "main-model", "spare-model", "spare-model"), requestedModels);
    }

    @Test
    void withoutAnApiKey_isNotConfigured_andNeverCallsOut() {
        OpenAiCompatibleProvider provider = provider("", "");

        assertFalse(provider.isConfigured());
        assertThrows(AiProviderException.class,
                () -> provider.streamChat(List.of(ChatMessage.user("hi")), piece -> { }));
        assertNull(lastRequestBody);
    }
}
