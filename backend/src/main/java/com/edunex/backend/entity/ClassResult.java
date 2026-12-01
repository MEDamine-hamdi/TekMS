package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The results of one class for one semester, with the state of their deliberation. */
@Entity
@Table(name = "class_results", uniqueConstraints = @UniqueConstraint(columnNames = {"class_id", "semester"}))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ClassResult extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "class_id", nullable = false)
    private Long classId;

    @Column(nullable = false, length = 10)
    private String semester;

    /** DRAFT, CALCULATED, PENDING_DELIBERATION, APPROVED or PUBLISHED. */
    @Column(nullable = false, length = 24)
    private String status = "DRAFT";

    @Column(name = "calculated_at")
    private LocalDateTime calculatedAt;

    @Column(name = "calculated_by", length = 200)
    private String calculatedBy;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approved_by", length = 200)
    private String approvedBy;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "published_by", length = 200)
    private String publishedBy;

    @Column(length = 1000)
    private String note;
}