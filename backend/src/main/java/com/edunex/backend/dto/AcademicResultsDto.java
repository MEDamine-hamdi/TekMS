package com.edunex.backend.dto;

import com.edunex.backend.service.AcademicCalculator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDateTime;
import java.util.List;

public final class AcademicResultsDto {

    private AcademicResultsDto() {
    }

    public record StatusView(Long classId, String className, String academicYear, String semester, String status, LocalDateTime calculatedAt,
                             String calculatedBy, LocalDateTime submittedAt, LocalDateTime approvedAt, String approvedBy,
                             LocalDateTime publishedAt, String publishedBy, String note, int students) {
    }

    public record BasketCell(Long id, String name, Double average, String status) {
    }

    public record StudentRow(Long studentId, String name, String number, Double average, String status, int creditsObtained,
                             int creditsTotal, List<BasketCell> baskets) {
    }

    public record ResultsView(StatusView status, List<StudentRow> rows) {
    }

    public record Detail(String name, String number, String classStatus, AcademicCalculator.SemesterResult result) {
    }

    public record AnnualRow(Long studentId, String name, String number, Double s1, String s1Status, Double s2, String s2Status, Double annual,
                            String status, int creditsObtained, int creditsTotal, String formula) {
    }

    public record AuditRow(Long id, String action, String actor, String details, LocalDateTime at) {
    }

    public record ReasonRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    public record StudentYear(Long classId, String className, String academicYear, AcademicCalculator.SemesterResult s1,
                              AcademicCalculator.SemesterResult s2, AcademicCalculator.AnnualResult annual) {
    }
}