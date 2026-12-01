package com.edunex.backend.controller;

import com.edunex.backend.service.ReportService;
import com.edunex.backend.service.TranscriptService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AcademicPdfController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final TranscriptService transcripts;
    private final ReportService reports;

    @GetMapping("/api/student/transcript-classes")
    @PreAuthorize("hasRole('STUDENT')")
    public List<TranscriptService.ClassOption> classes(Authentication auth) {
        return transcripts.available(auth.getName());
    }

    @GetMapping("/api/student/transcript")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<byte[]> student(@RequestParam Long classId, Authentication auth) {
        return pdf(transcripts.forStudent(auth.getName(), classId));
    }

    @GetMapping("/api/admin/academic/transcript")
    @PreAuthorize(ADMIN)
    public ResponseEntity<byte[]> admin(@RequestParam Long classId, @RequestParam Long studentId) {
        return pdf(transcripts.forAdmin(studentId, classId));
    }

    @GetMapping("/api/admin/academic/reports/{type}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<byte[]> report(@PathVariable String type, @RequestParam Long classId, @RequestParam String semester,
                                         @RequestParam(required = false) Long sessionId) {
        return pdf(reports.report(type, classId, semester, sessionId));
    }

    private static ResponseEntity<byte[]> pdf(TranscriptService.Pdf p) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(p.filename()).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(p.bytes());
    }
}