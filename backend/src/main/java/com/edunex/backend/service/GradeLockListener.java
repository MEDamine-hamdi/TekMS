package com.edunex.backend.service;

import com.edunex.backend.entity.Grade;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.PrePersist;

/** Hooked on the Grade entity: no way around it, whatever screen or import writes the grade. */
public class GradeLockListener {

    @PrePersist
    @PreUpdate
    @PreRemove
    public void check(Grade grade) {
        if (grade.getStudent() != null && grade.getSubject() != null) {
            ResultLockHolder.assertEditable(grade.getStudent().getId(), grade.getSubject().getId());
        }
    }
}