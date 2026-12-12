package org.minijira.taskapi.task;

import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(
        @NotNull(message = "status is required (TODO, IN_PROGRESS or DONE)")
        TaskStatus status) {
}
