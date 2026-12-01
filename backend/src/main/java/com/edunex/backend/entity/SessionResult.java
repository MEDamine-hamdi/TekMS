package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** The semester result of a student after the retake session (the original one stays in StudentResult). */
@Entity
@Table(name = "session_results", indexes = @Index(name = "idx_session_results_session", columnList = "session_id"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class SessionResult extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "previous_average")
    private Double previousAverage;

    @Column(name = "previous_status", length = 16)
    private String previousStatus;

    @Column(name = "semester_average")
    private Double semesterAverage;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String details;
}