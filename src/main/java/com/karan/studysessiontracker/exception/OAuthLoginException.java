package com.karan.studysessiontracker.exception;

/** A social sign-in that reached us but cannot be completed. The code is shown to the user by the sign-in page. */
public class OAuthLoginException extends RuntimeException {

    private final String code;

    public OAuthLoginException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
