package com.edunex.backend.repository;

import com.edunex.backend.entity.RetakeGradeHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface RetakeGradeHistoryRepository extends JpaRepository<RetakeGradeHistory, Long> {
    List<RetakeGradeHistory> findTop300BySessionIdOrderByAtDesc(Long sessionId);
}