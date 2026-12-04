package com.edunex.backend.repository;

import com.edunex.backend.entity.ProgressionDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgressionDecisionRepository extends JpaRepository<ProgressionDecision, Long> {

    List<ProgressionDecision> findBySetId(Long setId);

    Optional<ProgressionDecision> findBySetIdAndStudentId(Long setId, Long studentId);

    List<ProgressionDecision> findByStudentId(Long studentId);

    void deleteBySetId(Long setId);
}