package com.edunex.backend.controller;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.dto.AnnualDto;
import com.edunex.backend.dto.RetakeDto;
import com.edunex.backend.service.AnnualService;
import com.edunex.backend.service.RetakeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Deliberation of the retake results and of the annual results. */
@RestController
@RequiredArgsConstructor
public class DeliberationController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final RetakeService retakes;
    private final AnnualService annual;

    @PostMapping("/api/admin/academic/sessions/{id}/submit-results")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail submitResults(@PathVariable Long id, Authentication auth) {
        return retakes.submitResults(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/approve-results")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail approveResults(@PathVariable Long id, Authentication auth) {
        return retakes.approveResults(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/reject-results")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail rejectResults(@PathVariable Long id, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return retakes.rejectResults(id, auth.getName(), request.reason());
    }

    @GetMapping("/api/admin/academic/annual")
    @PreAuthorize(ADMIN)
    public AnnualDto.View view(@RequestParam Long classId) {
        return annual.get(classId);
    }

    @GetMapping("/api/admin/academic/annual/student")
    @PreAuthorize(ADMIN)
    public AnnualDto.Detail detail(@RequestParam Long classId, @RequestParam Long studentId) {
        return annual.detail(classId, studentId);
    }

    @GetMapping("/api/admin/academic/annual/audit")
    @PreAuthorize(ADMIN)
    public List<AcademicResultsDto.AuditRow> audit(@RequestParam Long classId) {
        return annual.auditLog(classId);
    }

    @PostMapping("/api/admin/academic/annual/calculate")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView calculate(@RequestParam Long classId, Authentication auth) {
        return annual.calculate(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/annual/submit")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView submit(@RequestParam Long classId, Authentication auth) {
        return annual.submit(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/annual/approve")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView approve(@RequestParam Long classId, Authentication auth) {
        return annual.approve(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/annual/reject")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView reject(@RequestParam Long classId, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return annual.reject(classId, auth.getName(), request.reason());
    }

    @PostMapping("/api/admin/academic/annual/publish")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView publish(@RequestParam Long classId, Authentication auth) {
        return annual.publish(classId, auth.getName());
    }

    @PostMapping("/api/admin/academic/annual/reopen")
    @PreAuthorize(ADMIN)
    public AnnualDto.StatusView reopen(@RequestParam Long classId, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return annual.reopen(classId, auth.getName(), request.reason());
    }

    @GetMapping("/api/student/annual")
    @PreAuthorize("hasRole('STUDENT')")
    public List<AnnualDto.StudentAnnual> mine(Authentication auth) {
        return annual.mine(auth.getName());
    }
}