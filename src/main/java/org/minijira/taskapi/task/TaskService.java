package org.minijira.taskapi.task;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class TaskService {

    private static final Comparator<Task> BOARD_ORDER = Comparator
            .comparing(Task::getPriority, Comparator.reverseOrder())
            .thenComparing(Task::getCreatedAt);

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<Task> findAll(TaskStatus status) {
        List<Task> tasks = status == null ? repository.findAll() : repository.findAllByStatus(status);
        return tasks.stream()
                .sorted(BOARD_ORDER)
                .toList();
    }

    @Transactional
    public Task create(String title, String description, Priority priority, String assignee) {
        Priority taskPriority = priority == null ? Priority.MEDIUM : priority;
        return repository.save(new Task(title, description, taskPriority, assignee));
    }

    @Transactional
    public Task changeStatus(long id, TaskStatus newStatus) {
        Task task = repository.findById(id).orElseThrow();
        task.moveTo(newStatus);
        return task;
    }

    @Transactional
    public void delete(long id) {
        repository.deleteById(id);
    }
}
