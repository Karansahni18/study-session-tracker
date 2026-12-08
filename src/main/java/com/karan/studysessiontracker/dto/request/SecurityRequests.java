package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Request bodies for two-factor sign-in, phone codes and account deletion. */
public final class SecurityRequests {

    private static final String E164 = "^\\+[1-9][0-9]{7,14}$";
    private static final String E164_MESSAGE = "Use the international format, e.g. +919876543210";

    private SecurityRequests() {
    }

    /** @param code a six-digit authenticator code, or a recovery code */
    public record TwoFactorLogin(
            @NotBlank(message = "Sign in again to get a new challenge") @Size(max = 600) String challenge,
            @NotBlank(message = "Enter the code") @Size(max = 20, message = "That code is too long") String code) {
    }

    public record Code(@NotBlank(message = "Enter the code") @Size(max = 20, message = "That code is too long") String code) {
    }

    public record Phone(@NotBlank(message = "Phone number is required") @Pattern(regexp = E164, message = E164_MESSAGE) String phone) {
    }

    public record PhoneCode(
            @NotBlank(message = "Phone number is required") @Pattern(regexp = E164, message = E164_MESSAGE) String phone,
            @NotBlank(message = "Enter the code") @Pattern(regexp = "^[0-9]{6}$", message = "The code has six digits") String code) {
    }

    /** @param currentPassword required unless the account has no password (social sign-in only) */
    public record DeleteAccount(@Size(max = 128) String currentPassword) {
    }
}
