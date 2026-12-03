package com.edunex.backend.controller;

import com.edunex.backend.dto.HistoryDto;
import com.edunex.backend.service.HistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class HistoryController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final HistoryService service;

    @GetMapping("/api/student/history")
    @PreAuthorize("hasRole('STUDENT')")
    public HistoryDto.View mine(Authentication auth) {
        return service.forStudent(auth.getName());
    }

    @GetMapping("/api/admin/academic/history")
    @PreAuthorize(ADMIN)
    public HistoryDto.View forStudent(@RequestParam Long studentId) {
        return service.forAdmin(studentId);
    }

    @GetMapping("/api/admin/academic/students")
    @PreAuthorize(ADMIN)
    public List<HistoryDto.StudentHit> students(@RequestParam(required = false) String q) {
        return service.searchStudents(q);
    }
}