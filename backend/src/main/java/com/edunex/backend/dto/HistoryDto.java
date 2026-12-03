package com.edunex.backend.dto;

import java.util.List;

public final class HistoryDto {

    private HistoryDto() {
    }

    public record SemesterEntry(String phase, Double average, String status, int credits, int creditsTotal, Double retakeAverage, String retakeStatus) {
    }

    public record AnnualEntry(String phase, Double average, String status, int credits, int creditsTotal) {
    }

    public record Year(Long classId, String className, String level, String academicYear, SemesterEntry s1, SemesterEntry s2, AnnualEntry annual) {
    }

    public record View(String name, String number, List<Year> years) {
    }

    public record StudentHit(Long id, String name, String number) {
    }
}