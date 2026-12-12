package org.minijira.taskapi.task;

import java.time.Instant;

public record TaskResponse(
        long id,
        String title,
        String description,
        TaskStatus status,
        Priority priority,
        String assignee,
        Instant createdAt) {

    static TaskResponse from(Task task) {
        return new TaskResponse(task.getId(), task.getTitle(), task.getDescription(), task.getStatus(),
                task.getPriority(), task.getAssignee(), task.getCreatedAt());
    }
}
