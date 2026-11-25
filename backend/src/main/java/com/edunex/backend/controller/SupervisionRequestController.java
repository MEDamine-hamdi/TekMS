package com.edunex.backend.controller;

import com.edunex.backend.dto.SupervisionRequestDto;
import com.edunex.backend.service.SupervisionRequestService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class SupervisionRequestController {

    private final SupervisionRequestService service;

    @GetMapping("/api/admin/exams/requests")
    @PreAuthorize("hasRole('ADMIN_AGENT') and hasAuthority('EXAMS_MANAGE')")
    public List<SupervisionRequestDto.Row> list(@RequestParam(required = false, defaultValue = "PENDING") String status) {
        return service.list("ALL".equalsIgnoreCase(status) ? null : status);
    }

    @PostMapping("/api/admin/exams/requests/{id}/approve")
    @PreAuthorize("hasRole('ADMIN_AGENT') and hasAuthority('EXAMS_MANAGE')")
    public SupervisionRequestDto.Row approve(@PathVariable Long id, Authentication auth) {
        return service.approve(id, auth.getName());
    }

    @PostMapping("/api/admin/exams/requests/{id}/reject")
    @PreAuthorize("hasRole('ADMIN_AGENT') and hasAuthority('EXAMS_MANAGE')")
    public SupervisionRequestDto.Row reject(@PathVariable Long id, @Valid @RequestBody SupervisionRequestDto.RejectRequest request, Authentication auth) {
        return service.reject(id, auth.getName(), request.reason());
    }

    @GetMapping("/api/professor/exams/requests")
    @PreAuthorize("hasRole('PROFESSOR')")
    public List<SupervisionRequestDto.Row> mine(Authentication auth) {
        return service.mine(auth.getName());
    }
}