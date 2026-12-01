package com.edunex.backend.repository;

import com.edunex.backend.entity.ClassResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface ClassResultRepository extends JpaRepository<ClassResult, Long> {

    Optional<ClassResult> findByClassIdAndSemester(Long classId, String semester);
}