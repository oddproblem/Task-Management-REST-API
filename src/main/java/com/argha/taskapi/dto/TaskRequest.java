package com.argha.taskapi.dto;

import com.argha.taskapi.model.Priority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class TaskRequest {

    @NotBlank(message = "Title is required")
    @Size(max = 200, message = "Title must be at most 200 characters")
    private String title;

    @Size(max = 2000, message = "Description must be at most 2000 characters")
    private String description;

    /** Optional; defaults to MEDIUM when omitted. */
    private Priority priority;

    /** Optional due date (ISO-8601, e.g. 2026-12-31). */
    private LocalDate dueDate;

    public TaskRequest(String title, String description) {
        this.title = title;
        this.description = description;
    }
}
