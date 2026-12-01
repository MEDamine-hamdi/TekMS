package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A subject inside a basket, with its coefficient and credits (chosen for this basket). */
@Entity
@Table(name = "basket_subjects", uniqueConstraints = @UniqueConstraint(columnNames = {"basket_id", "subject_id"}))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class BasketSubject extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "basket_id", nullable = false)
    private Long basketId;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(nullable = false)
    private double coefficient = 1;

    @Column(nullable = false)
    private int credits = 0;
}