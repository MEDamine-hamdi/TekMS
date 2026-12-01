package com.edunex.backend.repository;

import com.edunex.backend.entity.AcademicRules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AcademicRulesRepository extends JpaRepository<AcademicRules, Long> {
}