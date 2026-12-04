package com.edunex.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class ProgressionDto {

    private ProgressionDto() {
    }

    public record Rules(boolean conditionalEnabled, int maxMissingCredits, double minAnnualAverage) {
    }

    public record StatusView(Long classId, String className, String academicYear, String status, LocalDateTime calculatedAt, String calculatedBy,
                             LocalDateTime submittedAt, LocalDateTime approvedAt, String approvedBy, LocalDateTime publishedAt, String publishedBy,
                             String note, int students) {
    }

    public record Row(Long studentId, String name, String number, Double annualAverage, String annualStatus, int credits, int creditsTotal,
                      int missingCredits, String proposed, String overrideDecision, String finalDecision, String explanation, String overrideReason,
                      String overriddenBy) {
    }

    public record View(StatusView status, List<Row> rows) {
    }

    public record OverrideRequest(@NotBlank String decision, @Size(max = 500) String reason) {
    }

    public record StudentProgression(Long classId, String className, String academicYear, String decision, String explanation, Double annualAverage,
                                     int credits, int creditsTotal, int missingCredits, boolean byJury) {
    }
}