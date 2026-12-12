package org.minijira.taskapi.task;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private static final Comparator<Task> BOARD_ORDER = Comparator
            .comparing(Task::getPriority, Comparator.reverseOrder())
            .thenComparing(Task::getCreatedAt);

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<TaskResponse> findAll(TaskStatus status) {
        List<Task> tasks = status == null ? repository.findAll() : repository.findAllByStatus(status);
        return tasks.stream()
                .sorted(BOARD_ORDER)
                .map(TaskResponse::from)
                .toList();
    }

    @Transactional
    public TaskResponse create(CreateTaskRequest request) {
        Priority priority = request.priority() == null ? Priority.MEDIUM : request.priority();
        Task task = repository.save(new Task(
                request.title().trim(), blankToNull(request.description()), priority, blankToNull(request.assignee())));
        log.atInfo()
                .addKeyValue("taskId", task.getId())
                .addKeyValue("priority", priority)
                .log("Task {} created: '{}'", task.getId(), task.getTitle());
        return TaskResponse.from(task);
    }

    @Transactional
    public TaskResponse changeStatus(long id, TaskStatus newStatus) {
        Task task = repository.findById(id).orElseThrow(() -> new TaskNotFoundException(id));
        TaskStatus oldStatus = task.getStatus();
        if (oldStatus == newStatus) {
            log.atWarn()
                    .addKeyValue("taskId", id)
                    .addKeyValue("status", newStatus)
                    .log("Task {} is already {}, nothing to change", id, newStatus);
            return TaskResponse.from(task);
        }
        task.moveTo(newStatus);
        log.atInfo()
                .addKeyValue("taskId", id)
                .addKeyValue("fromStatus", oldStatus)
                .addKeyValue("toStatus", newStatus)
                .log("Task {} moved from {} to {}", id, oldStatus, newStatus);
        return TaskResponse.from(task);
    }

    @Transactional
    public void delete(long id) {
        if (!repository.existsById(id)) {
            throw new TaskNotFoundException(id);
        }
        repository.deleteById(id);
        log.atInfo()
                .addKeyValue("taskId", id)
                .log("Task {} deleted", id);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
