package com.edunex.backend.repository;

import com.edunex.backend.entity.AttendanceRestrictionRules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceRestrictionRulesRepository extends JpaRepository<AttendanceRestrictionRules, Long> {

}