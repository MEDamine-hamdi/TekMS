package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** How retakes work in this institution. */
@Entity
@Table(name = "retake_rules")
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class RetakeRules extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** REPLACE or KEEP_HIGHEST. */
    @Column(name = "grade_policy", nullable = false, length = 16)
    private String gradePolicy = "REPLACE";

    /** The retake grade can never exceed this value. Empty = no cap. */
    @Column(name = "cap_grade")
    private Double capGrade;

    /** BELOW_THRESHOLD_IN_FAILED_BASKETS, ALL_SUBJECTS_OF_FAILED_BASKETS or BELOW_THRESHOLD_IF_SEMESTER_FAILED. */
    @Column(nullable = false, length = 40)
    private String eligibility = "BELOW_THRESHOLD_IN_FAILED_BASKETS";

    /** The evaluation type that the retake replaces (EXAM, PRACTICAL...). */
    @Column(nullable = false, length = 20)
    private String component = "EXAM";

    @Column(name = "max_subjects")
    private Integer maxSubjects;
}