package com.karan.studysessiontracker.exception;

/** Too many attempts in a short time (429). */
public class RateLimitedException extends RuntimeException {

    public RateLimitedException(String message) {
        super(message);
    }
}
