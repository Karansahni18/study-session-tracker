package com.karan.studysessiontracker.dto.request;

import com.karan.studysessiontracker.entity.AccountStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(@NotNull(message = "Status is required") AccountStatus status) {
}
