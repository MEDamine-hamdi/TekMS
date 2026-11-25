package com.edunex.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

public final class TaskDto {

    private TaskDto() {
    }

    public record ProfAvail(Long id, String name, String email, boolean free, String reason) {
    }

    public record TaskRow(Long id, String title, String description, LocalDate date, LocalTime startTime, LocalTime endTime,
                          Long professorId, String professorName, String status, String createdBy, LocalDateTime createdAt,
                          LocalDateTime doneAt, String professorNote, String cancelReason) {
    }

    public record CreateTask(@NotBlank @Size(max = 200) String title, @Size(max = 2000) String description,
                             @NotNull LocalDate date, LocalTime startTime, LocalTime endTime,
                             @NotEmpty @Size(max = 20) List<Long> professorIds) {
    }

    public record NoteRequest(@Size(max = 1000) String note) {
    }

    public record CancelRequest(@Size(max = 500) String reason) {
    }
}