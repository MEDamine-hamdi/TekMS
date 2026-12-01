package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The academic regulations of one institution. Nothing here is a hard-coded regulation: everything is configurable. */
@Entity
@Table(name = "academic_rules")
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class AcademicRules extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "grading_scale", nullable = false)
    private double gradingScale = 20;

    @Column(name = "basket_threshold", nullable = false)
    private double basketThreshold = 8;

    @Column(name = "subject_threshold", nullable = false)
    private double subjectThreshold = 10;

    @Column(name = "semester_threshold", nullable = false)
    private double semesterThreshold = 10;

    @Column(name = "annual_threshold", nullable = false)
    private double annualThreshold = 10;

    /** COEFFICIENT or CREDIT. */
    @Column(name = "semester_method", nullable = false, length = 12)
    private String semesterMethod = "COEFFICIENT";

    /** EQUAL, CREDIT or CUSTOM. */
    @Column(name = "annual_method", nullable = false, length = 12)
    private String annualMethod = "EQUAL";

    @Column(name = "annual_weight_s1", nullable = false)
    private double annualWeightS1 = 1;

    @Column(name = "annual_weight_s2", nullable = false)
    private double annualWeightS2 = 1;

    @Column(name = "compensation_baskets", nullable = false)
    private boolean compensationBetweenBaskets = true;

    /** A basket below this average can never be compensated. Empty = no floor. */
    @Column(name = "basket_floor")
    private Double basketFloor;

    @Column(name = "compensation_semesters", nullable = false)
    private boolean compensationBetweenSemesters = true;

    /** BASKET_VALIDATED, SUBJECT_THRESHOLD or SEMESTER_VALIDATED. */
    @Column(name = "credit_rule", nullable = false, length = 20)
    private String creditRule = "BASKET_VALIDATED";

    /** PENDING (the subject waits for its missing assessment) or ZERO (a missing assessment counts as 0). */
    @Column(name = "missing_grade_policy", nullable = false, length = 10)
    private String missingGradePolicy = "PENDING";

    @Column(name = "subject_in_several_baskets", nullable = false)
    private boolean allowSubjectInSeveralBaskets = false;

    @Column(name = "decimals", nullable = false)
    private int decimals = 2;
}