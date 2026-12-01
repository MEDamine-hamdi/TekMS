package com.edunex.backend.repository;

import com.edunex.backend.entity.StudentResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface StudentResultRepository extends JpaRepository<StudentResult, Long> {

    List<StudentResult> findByClassResultId(Long classResultId);

    Optional<StudentResult> findByClassResultIdAndStudentId(Long classResultId, Long studentId);

    List<StudentResult> findByStudentId(Long studentId);

    void deleteByClassResultId(Long classResultId);
}