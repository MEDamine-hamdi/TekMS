package com.edunex.backend.repository;

import com.edunex.backend.entity.AcademicAudit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AcademicAuditRepository extends JpaRepository<AcademicAudit, Long> {

    List<AcademicAudit> findTop50ByClassIdAndSemesterOrderByAtDesc(Long classId, String semester);
}