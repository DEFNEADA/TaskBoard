package org.minijira.taskapi.task;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
2
public record CreateTaskRequest(
        @NotBlank(message = "title must not be blank")
        @Size(max = 200, message = "title must be at most 200 characters")
        String title,
        @Size(max = 2000, message = "description must be at most 2000 characters")
        String description,
        Priority priority,
        @Size(max = 100, message = "assignee must be at most 100 characters")
        String assignee) {
}
