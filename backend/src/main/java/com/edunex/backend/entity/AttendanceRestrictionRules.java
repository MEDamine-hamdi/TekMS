package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** Whether an elimination for absences affects the retake examinations. Nothing happens by default. */
@Entity
@Table(name = "attendance_restriction_rules")
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class AttendanceRestrictionRules extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** NONE (no effect), FLAG (shown to the administration) or EXCLUDE (no retake for a subject where the student is eliminated). */
    @Column(nullable = false, length = 10)
    private String mode = "NONE";
}