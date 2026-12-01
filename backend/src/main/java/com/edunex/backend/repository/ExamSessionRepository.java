package com.edunex.backend.repository;

import com.edunex.backend.entity.ExamSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExamSessionRepository extends JpaRepository<ExamSession, Long> {
    List<ExamSession> findByClassIdAndSemesterOrderByStartDateDesc(Long classId, String semester);
}