package com.edunex.backend.repository;

import com.edunex.backend.entity.InternshipDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface InternshipDocumentRepository extends JpaRepository<InternshipDocument, Long> {

    List<InternshipDocument> findByStudentId(Long studentId);

    Optional<InternshipDocument> findByInternshipIdAndKind(Long internshipId, String kind);

    List<InternshipDocument> findAllByOrderBySubmittedAtDesc();
}