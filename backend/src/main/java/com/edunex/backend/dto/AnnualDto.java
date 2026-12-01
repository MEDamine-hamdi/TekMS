package com.edunex.backend.dto;

import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;

import java.time.LocalDateTime;
import java.util.List;

public final class AnnualDto {

    private AnnualDto() {
    }

    public record StatusView(Long classId, String className, String academicYear, String status, LocalDateTime calculatedAt, String calculatedBy,
                             LocalDateTime submittedAt, LocalDateTime approvedAt, String approvedBy, LocalDateTime publishedAt, String publishedBy,
                             String note, int students) {
    }

    public record Row(Long studentId, String name, String number, Double s1, String s1Status, Double s2, String s2Status, Double annual,
                      String status, int creditsObtained, int creditsTotal) {
    }

    public record View(StatusView status, List<Row> rows) {
    }

    public record Detail(String name, String number, String classStatus, SemesterResult s1, SemesterResult s2, AnnualResult annual) {
    }

    public record StudentAnnual(Long classId, String className, String academicYear, SemesterResult s1, SemesterResult s2, AnnualResult annual) {
    }
}