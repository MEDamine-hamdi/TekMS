package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Weight of an evaluation type in the average of a subject. subjectId empty = the default of the institution. */
@Entity
@Table(name = "assessment_weights", indexes = @Index(name = "idx_assessment_weights_subject", columnList = "subject_id"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class AssessmentWeight extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "subject_id")
    private Long subjectId;

    @Column(name = "evaluation_type", nullable = false, length = 20)
    private String evaluationType;

    @Column(nullable = false)
    private double weight;
}