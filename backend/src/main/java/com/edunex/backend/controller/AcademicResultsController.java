package com.edunex.backend.controller;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.service.AcademicResultsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AcademicResultsController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final AcademicResultsService service;

    @GetMapping("/api/admin/academic/results")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.ResultsView results(@RequestParam Long classId, @RequestParam String semester) {
        return service.get(classId, semester);
    }

    @GetMapping("/api/admin/academic/results/student")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.Detail detail(@RequestParam Long classId, @RequestParam String semester, @RequestParam Long studentId) {
        return service.detail(classId, semester, studentId);
    }

    @GetMapping("/api/admin/academic/results/annual")
    @PreAuthorize(ADMIN)
    public List<AcademicResultsDto.AnnualRow> annual(@RequestParam Long classId) {
        return service.annual(classId);
    }

    @GetMapping("/api/admin/academic/audit")
    @PreAuthorize(ADMIN)
    public List<AcademicResultsDto.AuditRow> audit(@RequestParam Long classId, @RequestParam String semester) {
        return service.auditLog(classId, semester);
    }

    @PostMapping("/api/admin/academic/results/calculate")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView calculate(@RequestParam Long classId, @RequestParam String semester, Authentication auth) {
        return service.calculate(classId, semester, auth.getName());
    }

    @PostMapping("/api/admin/academic/results/submit")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView submit(@RequestParam Long classId, @RequestParam String semester, Authentication auth) {
        return service.submit(classId, semester, auth.getName());
    }

    @PostMapping("/api/admin/academic/results/approve")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView approve(@RequestParam Long classId, @RequestParam String semester, Authentication auth) {
        return service.approve(classId, semester, auth.getName());
    }

    @PostMapping("/api/admin/academic/results/reject")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView reject(@RequestParam Long classId, @RequestParam String semester,
                                                @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return service.reject(classId, semester, auth.getName(), request.reason());
    }

    @PostMapping("/api/admin/academic/results/publish")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView publish(@RequestParam Long classId, @RequestParam String semester, Authentication auth) {
        return service.publish(classId, semester, auth.getName());
    }

    @PostMapping("/api/admin/academic/results/reopen")
    @PreAuthorize(ADMIN)
    public AcademicResultsDto.StatusView reopen(@RequestParam Long classId, @RequestParam String semester,
                                                @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return service.reopen(classId, semester, auth.getName(), request.reason());
    }

    @GetMapping("/api/student/results")
    @PreAuthorize("hasRole('STUDENT')")
    public List<AcademicResultsDto.StudentYear> mine(Authentication auth) {
        return service.mine(auth.getName());
    }
}