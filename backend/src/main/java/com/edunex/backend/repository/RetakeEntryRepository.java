package com.edunex.backend.repository;

import com.edunex.backend.entity.RetakeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RetakeEntryRepository extends JpaRepository<RetakeEntry, Long> {
    List<RetakeEntry> findBySessionId(Long sessionId);

    List<RetakeEntry> findBySessionIdAndSubjectId(Long sessionId, Long subjectId);

    List<RetakeEntry> findByStudentId(Long studentId);
}