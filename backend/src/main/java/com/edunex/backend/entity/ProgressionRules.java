package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** How the progression to the next academic year is decided in this institution. */
@Entity
@Table(name = "progression_rules")
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ProgressionRules extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** When off, a year that is not validated always means repeating it. */
    @Column(name = "conditional_enabled", nullable = false)
    private boolean conditionalEnabled = false;

    /** Conditional progression: the student may miss at most this many credits. */
    @Column(name = "max_missing_credits", nullable = false)
    private int maxMissingCredits = 0;

    /** Conditional progression: the annual average must reach this value. */
    @Column(name = "min_annual_average", nullable = false)
    private double minAnnualAverage = 0;
}