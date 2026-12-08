package com.karan.studysessiontracker.exception;

/** The request was understood but is not acceptable (400). */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
