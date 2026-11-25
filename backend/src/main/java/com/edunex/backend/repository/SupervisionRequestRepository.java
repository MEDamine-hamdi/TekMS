package com.edunex.backend.repository;

import com.edunex.backend.entity.SupervisionRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupervisionRequestRepository extends JpaRepository<SupervisionRequest, Long> {

    List<SupervisionRequest> findByProfessorIdOrderByCreatedAtDesc(Long professorId);

    List<SupervisionRequest> findAllByOrderByCreatedAtDesc();
}