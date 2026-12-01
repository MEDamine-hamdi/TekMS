package com.edunex.backend.repository;

import com.edunex.backend.entity.RetakeRules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RetakeRulesRepository extends JpaRepository<RetakeRules, Long> {

}