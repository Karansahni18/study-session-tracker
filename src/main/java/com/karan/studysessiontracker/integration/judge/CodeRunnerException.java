package com.karan.studysessiontracker.integration.judge;

/** The code sandbox failed. The message is written for the end user. */
public class CodeRunnerException extends RuntimeException {

    public CodeRunnerException(String message) {
        super(message);
    }

    public CodeRunnerException(String message, Throwable cause) {
        super(message, cause);
    }
}
