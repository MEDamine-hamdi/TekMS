package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Audit log of the academic results: every calculation, decision, publication and reopening. */
@Entity
@Table(name = "academic_audit", indexes = @Index(name = "idx_academic_audit_class", columnList = "class_id, semester"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class AcademicAudit extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "class_id")
    private Long classId;

    @Column(length = 10)
    private String semester;

    @Column(nullable = false, length = 40)
    private String action;

    @Column(length = 200)
    private String actor;

    @Column(length = 1000)
    private String details;

    @Column(name = "at_time", nullable = false)
    private LocalDateTime at = LocalDateTime.now();
}