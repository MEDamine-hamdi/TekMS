package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A complaint of a student about a published result (a whole semester or one subject). */
@Entity
@Table(name = "grade_complaints", indexes = {@Index(name = "idx_grade_complaints_student", columnList = "student_id"),
        @Index(name = "idx_grade_complaints_status", columnList = "status")})
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class GradeComplaint extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(nullable = false, length = 10)
    private String semester;

    @Column(name = "subject_id")
    private Long subjectId;

    @Column(nullable = false, length = 1500)
    private String message;

    /** OPEN, IN_REVIEW, ACCEPTED, REJECTED or WITHDRAWN. */
    @Column(nullable = false, length = 12)
    private String status = "OPEN";

    /** The average that the student contests, as published when the complaint was filed. */
    @Column(name = "snapshot_average")
    private Double snapshotAverage;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @Column(name = "resolved_by", length = 200)
    private String resolvedBy;

    @Column(length = 1500)
    private String resolution;
}