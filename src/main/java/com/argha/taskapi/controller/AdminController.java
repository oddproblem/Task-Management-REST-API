package com.argha.taskapi.controller;

import com.argha.taskapi.dto.PageResponse;
import com.argha.taskapi.dto.RoleUpdateRequest;
import com.argha.taskapi.dto.TaskResponse;
import com.argha.taskapi.dto.UserResponse;
import com.argha.taskapi.model.Priority;
import com.argha.taskapi.service.TaskService;
import com.argha.taskapi.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/**
 * Admin-only endpoints. Protected twice: the URL rule for {@code /admin/**} in SecurityConfig,
 * and method security here, so removing either one alone does not open them up.
 */
@RestController
@RequestMapping("/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;
    private final TaskService taskService;

    @GetMapping("/users")
    public ResponseEntity<PageResponse<UserResponse>> users(
            @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(userService.getUsers(pageable));
    }

    @PatchMapping("/users/{id}/role")
    public ResponseEntity<UserResponse> updateRole(@PathVariable("id") Long id,
                                                   @Valid @RequestBody RoleUpdateRequest request) {
        return ResponseEntity.ok(userService.updateRole(id, request.getRole()));
    }

    /** Every user's tasks, with the same filters as {@code GET /tasks} plus {@code userId}. */
    @GetMapping("/tasks")
    public ResponseEntity<PageResponse<TaskResponse>> tasks(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) Boolean completed,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @PageableDefault(size = 20, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return ResponseEntity.ok(taskService.searchAllTasks(userId, completed, priority, dueFrom, dueTo, pageable));
    }
}
