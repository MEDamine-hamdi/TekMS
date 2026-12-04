package com.edunex.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AttendanceDto {

    private AttendanceDto() {
    }

    public record Rules(@NotBlank String mode) {
    }

    public record ExclusionRow(Long id, Long studentId, String studentName, String studentNumber, Long subjectId, String subjectName, int absences,
                               int maxAbsences, boolean overridden, String overrideReason, String overriddenBy) {
    }

    public record FlagRow(Long studentId, String studentName, String studentNumber, Long subjectId, String subjectName, int absences, int maxAbsences) {
    }

    public record View(String mode, List<ExclusionRow> exclusions, List<FlagRow> flagged) {
    }

    public record AllowRequest(@NotBlank @Size(max = 500) String reason) {
    }
}