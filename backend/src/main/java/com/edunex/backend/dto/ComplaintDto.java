package com.edunex.backend.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ComplaintDto {

    private ComplaintDto() {
    }

    public record Rules(@Min(0) @Max(365) int windowDays, @Min(1) @Max(50) int maxOpen) {
    }

    public record SubjectOpt(Long id, String name) {
    }

    public record Target(Long classId, String className, String academicYear, String semester, LocalDateTime publishedAt, boolean open,
                         String closedReason, List<SubjectOpt> subjects) {
    }

    public record Submit(@NotNull Long classId, @NotBlank String semester, Long subjectId, @NotBlank @Size(min = 10, max = 1500) String message) {
    }

    public record Message(@NotBlank @Size(max = 1500) String message) {
    }

    public record Row(Long id, Long studentId, String studentName, String studentNumber, Long classId, String className, String academicYear,
                      String semester, Long subjectId, String subjectName, String message, String status, Double snapshotAverage,
                      LocalDateTime createdAt, LocalDateTime resolvedAt, String resolvedBy, String resolution) {
    }

    public record EventRow(Long id, String action, String actor, String actorRole, String message, LocalDateTime at) {
    }

    public record Detail(Row row, List<EventRow> events) {
    }
}