package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/** The history of a complaint: every step, with who and when. */
@Entity
@Table(name = "complaint_events", indexes = @Index(name = "idx_complaint_events_complaint", columnList = "complaint_id"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class ComplaintEvent extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "complaint_id", nullable = false)
    private Long complaintId;

    @Column(nullable = false, length = 20)
    private String action;

    @Column(length = 200)
    private String actor;

    /** STUDENT or AGENT. */
    @Column(name = "actor_role", nullable = false, length = 10)
    private String actorRole;

    @Column(length = 1500)
    private String message;

    @Column(name = "at_time", nullable = false)
    private LocalDateTime at = LocalDateTime.now();
}