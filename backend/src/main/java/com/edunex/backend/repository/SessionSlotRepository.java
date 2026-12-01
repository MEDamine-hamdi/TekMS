package com.edunex.backend.repository;

import com.edunex.backend.entity.SessionSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface SessionSlotRepository extends JpaRepository<SessionSlot, Long> {
    List<SessionSlot> findBySessionId(Long sessionId);

    List<SessionSlot> findByProfessorId(Long professorId);

    List<SessionSlot> findByExamDate(LocalDate date);
}