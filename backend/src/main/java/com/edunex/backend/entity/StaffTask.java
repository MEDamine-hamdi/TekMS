package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** A task given by the administration to a free permanent professor. */
@Entity
@Table(name = "staff_tasks", indexes = @Index(name = "idx_staff_tasks_prof", columnList = "professor_id, task_date"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class StaffTask extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 2000)
    private String description;

    @Column(name = "task_date", nullable = false)
    private LocalDate taskDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Column(name = "professor_id", nullable = false)
    private Long professorId;

    /** ASSIGNED, IN_PROGRESS, DONE or CANCELLED. */
    @Column(nullable = false, length = 12)
    private String status = "ASSIGNED";

    @Column(name = "created_by_id")
    private Long createdById;

    @Column(name = "created_by", length = 200)
    private String createdBy;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "done_at")
    private LocalDateTime doneAt;

    @Column(name = "professor_note", length = 1000)
    private String professorNote;

    @Column(name = "cancel_reason", length = 500)
    private String cancelReason;
}