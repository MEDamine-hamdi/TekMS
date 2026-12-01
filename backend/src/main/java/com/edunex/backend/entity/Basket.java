package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A basket (panier): a group of subjects of one class in one semester. The academic year is the one of the class. */
@Entity
@Table(name = "baskets", indexes = @Index(name = "idx_baskets_class", columnList = "class_id, semester"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class Basket extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    /** S1 or S2. */
    @Column(nullable = false, length = 10)
    private String semester;

    /** Empty = the default basket threshold of the institution. */
    @Column(name = "threshold_override")
    private Double thresholdOverride;
}