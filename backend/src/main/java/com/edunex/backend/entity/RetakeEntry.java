package com.edunex.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** One student who must retake one subject in a session. The original values are frozen here. */
@Entity
@Table(name = "retake_entries", uniqueConstraints = @UniqueConstraint(columnNames = {"session_id", "student_id", "subject_id"}),
        indexes = @Index(name = "idx_retake_entries_student", columnList = "student_id"))
@Getter
@Setter
@NoArgsConstructor
@org.hibernate.annotations.Filter(name = "tenantFilter")
public class RetakeEntry extends com.edunex.backend.tenant.TenantOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "student_id", nullable = false)
    private Long studentId;

    @Column(name = "subject_id", nullable = false)
    private Long subjectId;

    @Column(length = 300)
    private String reason;

    /** The original grade of the replaced component (or the subject average when the subject has no such component). */
    @Column(name = "original_grade")
    private Double originalGrade;

    @Column(name = "original_average")
    private Double originalAverage;

    /** PENDING, PRESENT or ABSENT. */
    @Column(nullable = false, length = 10)
    private String participation = "PENDING";

    private Double grade;

    /** EMPTY, DRAFT, SUBMITTED or VALIDATED. */
    @Column(name = "grade_status", nullable = false, length = 10)
    private String gradeStatus = "EMPTY";

    /** The grade that counts after the retake rule (replace, keep the highest, cap). */
    @Column(name = "final_grade")
    private Double finalGrade;

    @Column(name = "return_note", length = 500)
    private String returnNote;

    @Column(name = "entered_by", length = 200)
    private String enteredBy;

    @Column(name = "entered_at")
    private LocalDateTime enteredAt;

    @Column(name = "validated_by", length = 200)
    private String validatedBy;

    @Column(name = "validated_at")
    private LocalDateTime validatedAt;
}