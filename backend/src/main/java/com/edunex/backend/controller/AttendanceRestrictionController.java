package com.edunex.backend.controller;

import com.edunex.backend.dto.AttendanceDto;
import com.edunex.backend.dto.RetakeDto;
import com.edunex.backend.service.AttendanceRestrictionService;
import com.edunex.backend.service.RetakeOverrideService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class AttendanceRestrictionController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final AttendanceRestrictionService service;
    private final RetakeOverrideService override;

    @GetMapping("/api/admin/academic/attendance-rules")
    @PreAuthorize(ADMIN)
    public AttendanceDto.Rules rules() {
        return service.rulesView();
    }

    @PutMapping("/api/admin/academic/attendance-rules")
    @PreAuthorize(ADMIN)
    public AttendanceDto.Rules update(@Valid @RequestBody AttendanceDto.Rules request, Authentication auth) {
        return service.update(request.mode(), auth.getName());
    }

    @GetMapping("/api/admin/academic/sessions/{id}/attendance")
    @PreAuthorize(ADMIN)
    public AttendanceDto.View view(@PathVariable Long id) {
        return service.view(id);
    }

    @PostMapping("/api/admin/academic/attendance-exclusions/{id}/allow")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail allow(@PathVariable Long id, @Valid @RequestBody AttendanceDto.AllowRequest request, Authentication auth) {
        return override.allow(id, request.reason(), auth.getName());
    }
}