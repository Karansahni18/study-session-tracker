package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** currentPassword may be omitted only by accounts that have no password yet (social sign-in). */
public record ChangePasswordRequest(
        @Size(max = 128, message = "Password must not exceed 128 characters") String currentPassword,
        @NotBlank(message = "New password is required")
        @Size(min = 10, max = 128, message = "Password must be between 10 and 128 characters") String newPassword) {
}
