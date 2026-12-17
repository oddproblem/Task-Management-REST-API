package com.argha.taskapi.dto;

import com.argha.taskapi.model.Priority;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskResponse {

    private Long id;
    private String title;
    private String description;
    private boolean completed;
    private Priority priority;
    private LocalDate dueDate;
    private Long userId;
    private Instant createdAt;
    private Instant updatedAt;
    private String createdBy;
    private Instant completedAt;
}
