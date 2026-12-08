package com.karan.studysessiontracker.integration.ai;

/** The AI provider failed. The message is written for the end user. */
public class AiProviderException extends RuntimeException {

    public AiProviderException(String message) {
        super(message);
    }

    public AiProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
