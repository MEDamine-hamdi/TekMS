package com.edunex.backend.repository;

import com.edunex.backend.entity.ProgressionSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProgressionSetRepository extends JpaRepository<ProgressionSet, Long> {

    Optional<ProgressionSet> findByClassId(Long classId);
}