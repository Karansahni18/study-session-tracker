package com.karan.studysessiontracker.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Task ids in the order they should appear. */
public record ReorderRequest(@NotNull @Size(max = 500) List<Long> ids) {
}
