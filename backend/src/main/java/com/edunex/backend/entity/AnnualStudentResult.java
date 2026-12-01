package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The frozen annual result of one student (both effective semester results and the annual calculation, as JSON). */
@Entity
@Table(name = "annual_student_results", indexes = {@Index(name = "idx_annual_results_set", columnList = "set_id"),
        @Index(name = "idx_annual_results_student", columnList = "student_id")})
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class AnnualStudentResult extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "set_id", nullable = false)
    private Long setId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "annual_average")
    private Double annualAverage;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(name = "credits_obtained", nullable = false)
    private int creditsObtained;

    @Column(name = "credits_total", nullable = false)
    private int creditsTotal;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String details;
}