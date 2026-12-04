package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The decision for one student: proposed by the rules, possibly changed by the jury (with a reason). */
@Entity
@Table(name = "progression_decisions", indexes = {@Index(name = "idx_progression_decisions_set", columnList = "set_id"),
        @Index(name = "idx_progression_decisions_student", columnList = "student_id")})
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ProgressionDecision extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "set_id", nullable = false)
    private Long setId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "annual_average")
    private Double annualAverage;

    @Column(name = "annual_status", length = 16)
    private String annualStatus;

    @Column(name = "credits_obtained", nullable = false)
    private int creditsObtained;

    @Column(name = "credits_total", nullable = false)
    private int creditsTotal;

    @Column(name = "missing_credits", nullable = false)
    private int missingCredits;

    /** PROMOTED, CONDITIONAL, REPEAT or PENDING, as proposed by the rules. */
    @Column(nullable = false, length = 12)
    private String proposed;

    /** The decision that counts: the jury's one when there is one, otherwise the proposed one. */
    @Column(name = "final_decision", nullable = false, length = 12)
    private String finalDecision;

    @Column(length = 600)
    private String explanation;

    @Column(name = "override_decision", length = 12)
    private String overrideDecision;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @Column(name = "overridden_by", length = 200)
    private String overriddenBy;

    @Column(name = "overridden_at")
    private LocalDateTime overriddenAt;
}