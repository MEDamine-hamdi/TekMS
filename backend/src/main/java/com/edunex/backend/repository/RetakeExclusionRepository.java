package com.edunex.backend.repository;

import com.edunex.backend.entity.RetakeExclusion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RetakeExclusionRepository extends JpaRepository<RetakeExclusion, Long> {

    List<RetakeExclusion> findBySessionId(Long sessionId);

    Optional<RetakeExclusion> findBySessionIdAndStudentIdAndSubjectId(Long sessionId, Long studentId, Long subjectId);
}