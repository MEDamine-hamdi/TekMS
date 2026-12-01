package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** An examination session of a class and semester: the main one or the retake one. */
@Entity
@Table(name = "exam_sessions", indexes = @Index(name = "idx_exam_sessions_class", columnList = "class_id, semester"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ExamSession extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    /** MAIN or RETAKE. */
    @Column(nullable = false, length = 10)
    private String type;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(nullable = false, length = 10)
    private String semester;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    /** DRAFT, SCHEDULED, COMPLETED or PUBLISHED. */
    @Column(nullable = false, length = 12)
    private String status = "DRAFT";

    @Column(length = 500)
    private String note;

    @Column(name = "created_by", length = 200)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "results_published_at")
    private LocalDateTime resultsPublishedAt;
}