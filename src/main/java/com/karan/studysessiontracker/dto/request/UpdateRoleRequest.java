package com.karan.studysessiontracker.dto.request;

import com.karan.studysessiontracker.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UpdateRoleRequest(@NotNull(message = "Role is required") Role role) {
}
