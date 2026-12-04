package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** A student kept out of a retake because of his absences, unless an agent allows him (with a reason). */
@Entity
@Table(name = "retake_exclusions", uniqueConstraints = @UniqueConstraint(columnNames = {"session_id", "student_id", "subject_id"}))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class RetakeExclusion extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(nullable = false)
    private boolean overridden = false;

    @Column(name = "override_reason", length = 500)
    private String overrideReason;

    @Column(name = "overridden_by", length = 200)
    private String overriddenBy;

    @Column(name = "overridden_at")
    private LocalDateTime overriddenAt;
}