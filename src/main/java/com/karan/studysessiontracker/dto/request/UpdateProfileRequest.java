package com.karan.studysessiontracker.dto.request;

import com.karan.studysessiontracker.entity.UserType;
import jakarta.validation.constraints.Size;

/** Every field is optional; only the ones sent are changed. */
public record UpdateProfileRequest(
        @Size(max = 60, message = "Name must not exceed 60 characters") String displayName,
        @Size(max = 64, message = "Timezone is too long") String timezone,
        UserType userType) {
}
