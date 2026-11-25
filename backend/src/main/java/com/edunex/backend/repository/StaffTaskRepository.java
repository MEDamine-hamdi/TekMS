package com.edunex.backend.repository;

import com.edunex.backend.entity.StaffTask;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface StaffTaskRepository extends JpaRepository<StaffTask, Long> {

    List<StaffTask> findByProfessorIdOrderByTaskDateAscStartTimeAsc(Long professorId);

    List<StaffTask> findAllByOrderByTaskDateDescStartTimeAsc();

    List<StaffTask> findByTaskDate(LocalDate date);
}