package com.karan.studysessiontracker.integration.ai;

import java.util.List;
import java.util.function.Consumer;

/**
 * The language model behind the tutor. The rest of the app only knows this interface,
 * so changing provider or model never touches the tutor logic.
 */
public interface AiProvider {

    /** False when no API key has been set; the tutor is then shown as unavailable. */
    boolean isConfigured();

    String modelName();

    /**
     * Sends the conversation and passes the reply to {@code onText} piece by piece as it is generated.
     *
     * @throws AiProviderException if the provider cannot be reached or refuses the request
     */
    void streamChat(List<ChatMessage> messages, Consumer<String> onText);

    /**
     * Sends the conversation and returns the whole reply, which the model is told must be a JSON object.
     *
     * @throws AiProviderException if the provider cannot be reached or refuses the request
     */
    String completeJson(List<ChatMessage> messages);
}
