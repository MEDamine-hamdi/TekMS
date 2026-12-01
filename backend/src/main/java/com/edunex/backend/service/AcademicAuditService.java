package com.edunex.backend.service;

import com.edunex.backend.entity.AcademicAudit;
import com.edunex.backend.repository.AcademicAuditRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AcademicAuditService {

    private final AcademicAuditRepository audit;

    @Transactional
    public void record(Long classId, String semester, String action, String actor, String details) {
        AcademicAudit a = new AcademicAudit();
        a.setClassId(classId);
        a.setSemester(semester);
        a.setAction(action);
        a.setActor(actor);
        a.setDetails(details == null ? null : (details.length() > 1000 ? details.substring(0, 1000) : details));
        audit.save(a);
    }
}