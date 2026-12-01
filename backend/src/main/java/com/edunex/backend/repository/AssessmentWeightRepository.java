package com.edunex.backend.repository;

import com.edunex.backend.entity.AssessmentWeight;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface AssessmentWeightRepository extends JpaRepository<AssessmentWeight, Long> {

    List<AssessmentWeight> findBySubjectIdIsNull();

    List<AssessmentWeight> findBySubjectId(Long subjectId);

    void deleteBySubjectId(Long subjectId);

    void deleteBySubjectIdIsNull();
}