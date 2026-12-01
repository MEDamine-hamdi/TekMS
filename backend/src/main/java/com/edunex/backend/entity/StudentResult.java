package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The frozen result of one student for one semester (the full breakdown is kept as JSON). */
@Entity
@Table(name = "student_results", indexes = {@Index(name = "idx_student_results_student", columnList = "student_id"),
        @Index(name = "idx_student_results_set", columnList = "class_result_id")})
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class StudentResult extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "class_result_id", nullable = false)
    private Long classResultId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "semester_average")
    private Double semesterAverage;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "credits_obtained", nullable = false)
    private int creditsObtained;

    @Column(name = "credits_total", nullable = false)
    private int creditsTotal;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String details;
}