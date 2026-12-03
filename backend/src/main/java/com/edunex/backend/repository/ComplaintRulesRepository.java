package com.edunex.backend.repository;

import com.edunex.backend.entity.ComplaintRules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ComplaintRulesRepository extends JpaRepository<ComplaintRules, Long> {
}