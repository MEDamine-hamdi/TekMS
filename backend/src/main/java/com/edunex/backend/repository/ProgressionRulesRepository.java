package com.edunex.backend.repository;

import com.edunex.backend.entity.ProgressionRules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgressionRulesRepository extends JpaRepository<ProgressionRules, Long> {

}