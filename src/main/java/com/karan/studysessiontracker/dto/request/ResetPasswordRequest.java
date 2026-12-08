package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank(message = "Token is required") @Size(max = 200, message = "Token is too long") String token,
        @NotBlank(message = "New password is required")
        @Size(min = 10, max = 128, message = "Password must be between 10 and 128 characters") String newPassword) {
}
