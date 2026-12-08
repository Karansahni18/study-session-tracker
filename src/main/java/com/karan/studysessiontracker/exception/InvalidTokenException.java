package com.karan.studysessiontracker.exception;

/** A refresh, verification or reset token is missing, unknown, expired or already used (401). */
public class InvalidTokenException extends RuntimeException {

    public InvalidTokenException(String message) {
        super(message);
    }
}
