package com.edunex.backend.repository;

import com.edunex.backend.entity.AnnualResultSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AnnualResultSetRepository extends JpaRepository<AnnualResultSet, Long> {

    Optional<AnnualResultSet> findByClassId(Long classId);
}