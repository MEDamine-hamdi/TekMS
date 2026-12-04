package com.edunex.backend.controller;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.dto.ProgressionDto;
import com.edunex.backend.service.ProgressionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ProgressionController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final ProgressionService service;

    @GetMapping("/api/admin/academic/progression-rules")
    @PreAuthorize(ADMIN)
    public ProgressionDto.Rules rules() {
        return service.rulesView();
    }

    @PutMapping("/api/admin/academic/progression-rules")
    @PreAuthorize(ADMIN)
    public ProgressionDto.Rules updateRules(@RequestBody ProgressionDto.Rules request) {
        return service.updateRules(request);
    }

    @GetMapping("/api/admin/academic/progression")
    @PreAuthorize(ADMIN)
    public ProgressionDto.View view(@RequestParam Long classId) {
        return service.get(classId);
    }

    @GetMapping("/api/admin/academic/progression/audit")
    @PreAuthorize(ADMIN)
    public List<AcademicResultsDto.AuditRow> audit(@RequestParam Long classId) {
        return service.auditLog(classId);
    }

    @PostMapping("/api/admin/academic/progression/calculate")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView calculate(@RequestParam Long classId, Authentication auth) {
        return service.calculate(classId, auth.getName());
    }

    @PutMapping("/api/admin/academic/progression/override")
    @PreAuthorize(ADMIN)
    public ProgressionDto.Row override(@RequestParam Long classId, @RequestParam Long studentId, @Valid @RequestBody ProgressionDto.OverrideRequest request,
                                       Authentication auth) {
        return service.override(classId, studentId, request, auth.getName());
    }

    @PostMapping("/api/admin/academic/progression/submit")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView submit(@RequestParam Long classId, Authentication auth) {
        return service.submit(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/progression/approve")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView approve(@RequestParam Long classId, Authentication auth) {
        return service.approve(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/progression/reject")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView reject(@RequestParam Long classId, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return service.reject(classId, auth.getName(), request.reason());
    }

    @PostMapping("/api/admin/academic/progression/publish")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView publish(@RequestParam Long classId, Authentication auth) {
        return service.publish(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/progression/reopen")
    @PreAuthorize(ADMIN)
    public ProgressionDto.StatusView reopen(@RequestParam Long classId, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return service.reopen(classId, auth.getName(), request.reason());
    }

    @GetMapping("/api/student/progression")
    @PreAuthorize("hasRole('STUDENT')")
    public List<ProgressionDto.StudentProgression> mine(Authentication auth) {
        return service.mine(auth.getName());
    }
}