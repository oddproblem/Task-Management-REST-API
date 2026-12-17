package com.argha.taskapi.service;

import com.argha.taskapi.dto.PageResponse;
import com.argha.taskapi.dto.TaskRequest;
import com.argha.taskapi.dto.TaskResponse;
import com.argha.taskapi.exception.ResourceNotFoundException;
import com.argha.taskapi.model.Priority;
import com.argha.taskapi.model.Task;
import com.argha.taskapi.model.User;
import com.argha.taskapi.repository.TaskRepository;
import com.argha.taskapi.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TaskService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    @Transactional
    public TaskResponse createTask(TaskRequest request) {
        User user = getAuthenticatedUser();

        Task task = new Task();
        task.setTitle(request.getTitle());
        task.setDescription(request.getDescription());
        task.setCompleted(false);
        task.setPriority(request.getPriority() != null ? request.getPriority() : Priority.MEDIUM);
        task.setDueDate(request.getDueDate());
        task.setUser(user);

        Task saved = taskRepository.save(task);
        return toResponse(saved);
    }

    /** All of the current user's tasks, unpaginated. Kept for internal use; the API uses {@link #searchMyTasks}. */
    @Transactional(readOnly = true)
    public List<TaskResponse> getTasksForCurrentUser() {
        User user = getAuthenticatedUser();
        return taskRepository.findByUserId(user.getId()).stream()
                .map(this::toResponse)
                .collect(Collectors.toList());
    }

    /** The current user's tasks, filtered and paginated. Users can never see other users' tasks here. */
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> searchMyTasks(Boolean completed, Priority priority,
                                                    LocalDate dueFrom, LocalDate dueTo, Pageable pageable) {
        User user = getAuthenticatedUser();
        return PageResponse.from(taskRepository
                .search(user.getId(), completed, priority, dueFrom, dueTo, pageable)
                .map(this::toResponse));
    }

    /** Every user's tasks (optionally one user's), filtered and paginated. Only callable by ADMIN, see AdminController. */
    @Transactional(readOnly = true)
    public PageResponse<TaskResponse> searchAllTasks(Long userId, Boolean completed, Priority priority,
                                                     LocalDate dueFrom, LocalDate dueTo, Pageable pageable) {
        return PageResponse.from(taskRepository
                .search(userId, completed, priority, dueFrom, dueTo, pageable)
                .map(this::toResponse));
    }

    @Transactional(readOnly = true)
    public TaskResponse getTaskById(Long id) {
        return toResponse(findOwnedTask(id, getAuthenticatedUser()));
    }

    @Transactional
    public TaskResponse updateTask(Long id, TaskRequest request) {
        Task task = findOwnedTask(id, getAuthenticatedUser());

        task.setTitle(request.getTitle());
        task.setDescription(request.getDescription());
        if (request.getPriority() != null) {
            task.setPriority(request.getPriority());
        }
        task.setDueDate(request.getDueDate());

        Task updated = taskRepository.save(task);
        return toResponse(updated);
    }

    @Transactional
    public TaskResponse toggleComplete(Long id) {
        Task task = findOwnedTask(id, getAuthenticatedUser());
        task.setCompleted(!task.isCompleted());
        task.setCompletedAt(task.isCompleted() ? Instant.now() : null);
        Task updated = taskRepository.save(task);
        return toResponse(updated);
    }

    @Transactional
    public void deleteTask(Long id) {
        Task task = findOwnedTask(id, getAuthenticatedUser());
        taskRepository.delete(task);
    }

    /**
     * Loads a task and checks that the caller owns it. A task owned by someone else is reported as
     * "not found" (404), not "forbidden" (403), so the API does not reveal which task ids exist.
     */
    private Task findOwnedTask(Long id, User user) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with id: " + id));

        if (!task.getUser().getId().equals(user.getId())) {
            throw new ResourceNotFoundException("Task not found with id: " + id);
        }
        return task;
    }

    private User getAuthenticatedUser() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found"));
    }

    private TaskResponse toResponse(Task task) {
        return new TaskResponse(
                task.getId(),
                task.getTitle(),
                task.getDescription(),
                task.isCompleted(),
                task.getPriority(),
                task.getDueDate(),
                task.getUser().getId(),
                task.getCreatedAt(),
                task.getUpdatedAt(),
                task.getCreatedBy(),
                task.getCompletedAt()
        );
    }
}
