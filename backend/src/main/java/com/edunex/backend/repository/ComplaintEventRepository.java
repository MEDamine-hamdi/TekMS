package com.edunex.backend.repository;

import com.edunex.backend.entity.ComplaintEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ComplaintEventRepository extends JpaRepository<ComplaintEvent, Long> {

    List<ComplaintEvent> findByComplaintIdOrderByAtAsc(Long complaintId);
}