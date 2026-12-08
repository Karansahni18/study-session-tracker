package com.karan.studysessiontracker.integration.ai;

import com.karan.studysessiontracker.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * Talks to any service that implements the OpenAI "chat completions" API. Google Gemini, Groq,
 * OpenRouter and a local Ollama all do, so the provider is chosen purely by configuration:
 * AI_BASE_URL, AI_API_KEY, AI_MODEL and AI_FALLBACK_MODEL.
 * <p>
 * Free tiers are often overloaded. A model that answers "busy" (HTTP 503) is retried once, and if
 * it stays busy or does not answer in time, the fallback model is used for that request instead.
 */
@Component
public class OpenAiCompatibleProvider implements AiProvider {

    private static final Logger log = LoggerFactory.getLogger(OpenAiCompatibleProvider.class);

    /** How often, and how long apart, a "model is busy" answer is retried before moving on. */
    static final int BUSY_RETRIES = 1;
    static final Duration BUSY_RETRY_DELAY = Duration.ofMillis(1500);

    /** How long the main model is left alone after it failed and the fallback had to step in. */
    static final Duration MAIN_MODEL_REST = Duration.ofMinutes(5);

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final String fallbackModel;
    private final Duration firstByteTimeout;
    private final JsonMapper json;
    private volatile long mainModelRestingUntil;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    public OpenAiCompatibleProvider(AppProperties properties, JsonMapper json) {
        this(properties.ai().baseUrl(), properties.ai().apiKey(), properties.ai().model(),
                properties.ai().fallbackModel(), Duration.ofSeconds(45), json);
    }

    /**
     * @param fallbackModel    used when {@code model} is busy or silent; blank for none
     * @param firstByteTimeout how long to wait for a model to start answering before giving up on it
     */
    public OpenAiCompatibleProvider(String baseUrl, String apiKey, String model, String fallbackModel,
                                    Duration firstByteTimeout, JsonMapper json) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.apiKey = apiKey;
        this.model = model;
        this.fallbackModel = fallbackModel == null ? "" : fallbackModel.trim();
        this.firstByteTimeout = firstByteTimeout;
        this.json = json;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    @Override
    public String modelName() {
        return model;
    }

    @Override
    public void streamChat(List<ChatMessage> messages, Consumer<String> onText) {
        HttpResponse<Stream<String>> response = send(messages, true, false, HttpResponse.BodyHandlers.ofLines());

        try (Stream<String> lines = response.body()) {
            // Server-sent events: each line "data: {json}" carries the next piece of text; "data: [DONE]" ends it.
            Iterator<String> iterator = lines.iterator();
            while (iterator.hasNext()) {
                String line = iterator.next();
                if (!line.startsWith("data:")) {
                    continue;
                }
                String data = line.substring(5).trim();
                if (data.equals("[DONE]")) {
                    break;
                }
                String text = textOf(data, "delta");
                if (!text.isEmpty()) {
                    onText.accept(text);
                }
            }
        }
    }

    @Override
    public String completeJson(List<ChatMessage> messages) {
        String text = textOf(send(messages, false, true, HttpResponse.BodyHandlers.ofString()).body(), "message");
        if (text.isBlank()) {
            throw new AiProviderException("The AI returned an empty answer. Please try again");
        }
        return text;
    }

    /**
     * Sends the request to the main model, then to the fallback model if the main one is busy or silent.
     * Returns only a successful (HTTP 200) response. Whether a model is usable is known from the status
     * line, before any of the reply has been read, so trying another model can never duplicate text.
     */
    private <T> HttpResponse<T> send(List<ChatMessage> messages, boolean stream, boolean jsonReply,
                                     HttpResponse.BodyHandler<T> handler) {
        if (!isConfigured()) {
            throw new AiProviderException("The AI tutor is not configured on this server");
        }

        boolean hasFallback = !fallbackModel.isEmpty() && !fallbackModel.equals(model);
        List<String> candidates = new ArrayList<>(List.of(model));
        if (hasFallback) {
            // While the main model is resting after a failure, ask the fallback first.
            candidates.add(System.currentTimeMillis() < mainModelRestingUntil ? 0 : 1, fallbackModel);
        }

        AiProviderException lastFailure = null;
        for (String candidate : candidates) {
            try {
                HttpResponse<T> response = sendTo(candidate, messages, stream, jsonReply, handler);
                if (response.statusCode() == 200) {
                    return response;
                }
                lastFailure = failure(candidate, response.statusCode(), drain(response));
                if (response.statusCode() != 503) {
                    // A bad key, a wrong model name or a rate limit will not be cured by another model.
                    throw lastFailure;
                }
                restMainModelIf(hasFallback && candidate.equals(model));
            } catch (HttpTimeoutException e) {
                restMainModelIf(hasFallback && candidate.equals(model));
                log.warn("AI model {} did not start answering within {} s", candidate, firstByteTimeout.toSeconds());
                lastFailure = new AiProviderException(
                        "The AI service is not responding right now. Please try again in a moment", e);
            } catch (IOException e) {
                throw new AiProviderException("Could not reach the AI service. Please try again", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AiProviderException("The request to the AI service was interrupted", e);
            }
        }
        throw lastFailure;
    }

    /** After the main model was busy or silent, later requests skip the wait and start with the fallback for a while. */
    private void restMainModelIf(boolean mainModelFailed) {
        if (mainModelFailed) {
            mainModelRestingUntil = System.currentTimeMillis() + MAIN_MODEL_REST.toMillis();
        }
    }

    /** One model, with a short retry while it answers "busy". */
    private <T> HttpResponse<T> sendTo(String candidate, List<ChatMessage> messages, boolean stream,
                                       boolean jsonReply, HttpResponse.BodyHandler<T> handler)
            throws IOException, InterruptedException {

        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions"))
                .timeout(firstByteTimeout)
                .header("Authorization", "Bearer " + apiKey)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body(candidate, messages, stream, jsonReply)))
                .build();

        HttpResponse<T> response = http.send(request, handler);
        for (int attempt = 1; response.statusCode() == 503 && attempt <= BUSY_RETRIES; attempt++) {
            drain(response);
            Thread.sleep(BUSY_RETRY_DELAY.toMillis() * attempt);
            response = http.send(request, handler);
        }
        return response;
    }

    private String body(String candidate, List<ChatMessage> messages, boolean stream, boolean jsonReply) {
        ObjectNode root = json.createObjectNode();
        root.put("model", candidate);
        root.put("stream", stream);
        if (jsonReply) {
            root.putObject("response_format").put("type", "json_object");
        }
        ArrayNode array = root.putArray("messages");
        for (ChatMessage message : messages) {
            array.addObject().put("role", message.role()).put("content", message.content());
        }
        return json.writeValueAsString(root);
    }

    /** Reads what is left of an error response (for the log) and releases its connection. */
    private static String drain(HttpResponse<?> response) {
        Object body = response.body();
        if (body instanceof String text) {
            return text;
        }
        if (body instanceof Stream<?> lines) {
            try (lines) {
                return String.join("\n", lines.limit(40).map(String::valueOf).toList());
            }
        }
        return "";
    }

    /** Reads choices[0].{field}.content, tolerating anything unexpected by returning an empty string. */
    private String textOf(String payload, String field) {
        try {
            JsonNode content = json.readTree(payload).path("choices").path(0).path(field).path("content");
            return content.isString() ? content.asString() : "";
        } catch (JacksonException e) {
            return "";
        }
    }

    private AiProviderException failure(String candidate, int status, String responseBody) {
        log.warn("AI model {} answered {}: {}", candidate, status,
                responseBody == null ? "" : responseBody.substring(0, Math.min(500, responseBody.length())));
        return new AiProviderException(switch (status) {
            case 429 -> "The AI service is at its rate limit right now. Wait a minute and try again";
            case 401, 403 -> "The AI service rejected the server's API key";
            case 404 -> "The AI model '" + candidate + "' was not found. Check AI_MODEL";
            case 503 -> "The AI model is very busy right now. Please try again in a moment";
            default -> "The AI service returned an error (" + status + "). Please try again";
        });
    }
}
