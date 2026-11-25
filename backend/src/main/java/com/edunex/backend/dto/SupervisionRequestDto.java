package com.edunex.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

public final class SupervisionRequestDto {

    private SupervisionRequestDto() {
    }

    public record Row(Long id, Long examId, String subjectName, String examType, LocalDate date, LocalTime startTime,
                      LocalTime endTime, String room, int needed, int confirmed, Long professorId, String professorName,
                      String professorEmail, String status, LocalDateTime createdAt, String decidedBy,
                      LocalDateTime decidedAt, String note) {
    }

    public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
    }
}