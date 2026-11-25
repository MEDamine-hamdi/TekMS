package com.edunex.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class InternshipDocDto {

    private InternshipDocDto() {
    }

    public record DocView(Long id, String kind, String status, String fileName, LocalDateTime submittedAt, String reviewedBy,
                          LocalDateTime reviewedAt, String reviewNote) {
    }

    public record Item(Long internshipId, String title, String company, LocalDate startDate, LocalDate endDate, boolean finished,
                       List<DocView> documents) {
    }

    public record AdminRow(Long id, String kind, String status, String studentName, String studentNumber, Long internshipId,
                           String internshipTitle, String company, String fileName, LocalDateTime submittedAt, String reviewedBy,
                           LocalDateTime reviewedAt, String reviewNote) {
    }

    public record AcceptRequest(@Size(max = 1000) String note) {
    }

    public record RejectRequest(@NotBlank @Size(max = 1000) String reason) {
    }
}