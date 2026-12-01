package com.edunex.backend.repository;

import com.edunex.backend.entity.SessionResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SessionResultRepository extends JpaRepository<SessionResult, Long> {
    List<SessionResult> findBySessionId(Long sessionId);

    Optional<SessionResult> findBySessionIdAndStudentId(Long sessionId, Long studentId);

    void deleteBySessionId(Long sessionId);
}