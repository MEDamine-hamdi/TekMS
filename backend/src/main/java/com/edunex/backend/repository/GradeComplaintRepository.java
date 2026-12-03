package com.edunex.backend.repository;

import com.edunex.backend.entity.GradeComplaint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface GradeComplaintRepository extends JpaRepository<GradeComplaint, Long> {

    List<GradeComplaint> findByStudentIdOrderByCreatedAtDesc(Long studentId);

    List<GradeComplaint> findTop300ByOrderByCreatedAtDesc();
}