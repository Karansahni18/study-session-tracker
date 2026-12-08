package com.karan.studysessiontracker.exception;

/** The feature exists but this server has not been configured for it, or the outside service it needs failed (503). */
public class FeatureUnavailableException extends RuntimeException {

    public FeatureUnavailableException(String message) {
        super(message);
    }
}
