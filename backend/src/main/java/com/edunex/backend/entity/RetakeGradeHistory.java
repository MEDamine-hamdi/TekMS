package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** Permanent history of every change of a retake grade. */
@Entity
@Table(name = "retake_grade_history", indexes = @Index(name = "idx_retake_history_session", columnList = "session_id"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class RetakeGradeHistory extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "entry_id", nullable = false)
    private Long entryId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(nullable = false, length = 20)
    private String action;

    @Column(name = "old_grade")
    private Double oldGrade;

    @Column(name = "new_grade")
    private Double newGrade;

    @Column(length = 200)
    private String actor;

    @Column(length = 500)
    private String reason;

    @Column(name = "at_time", nullable = false)
    private LocalDateTime at = LocalDateTime.now();
}