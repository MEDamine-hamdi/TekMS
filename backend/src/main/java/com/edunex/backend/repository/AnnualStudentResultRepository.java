package com.edunex.backend.repository;

import com.edunex.backend.entity.AnnualStudentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AnnualStudentResultRepository extends JpaRepository<AnnualStudentResult, Long> {

    List<AnnualStudentResult> findBySetId(Long setId);

    Optional<AnnualStudentResult> findBySetIdAndStudentId(Long setId, Long studentId);

    List<AnnualStudentResult> findByStudentId(Long studentId);

    void deleteBySetId(Long setId);
}