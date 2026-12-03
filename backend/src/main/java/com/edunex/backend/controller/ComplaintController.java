package com.edunex.backend.controller;

import com.edunex.backend.dto.ComplaintDto;
import com.edunex.backend.service.ComplaintService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ComplaintController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";
    private static final String STUDENT = "hasRole('STUDENT')";

    private final ComplaintService service;

    // ---------- student ----------

    @GetMapping("/api/student/complaints/targets")
    @PreAuthorize(STUDENT)
    public List<ComplaintDto.Target> targets(Authentication auth) {
        return service.targets(auth.getName());
    }

    @GetMapping("/api/student/complaints")
    @PreAuthorize(STUDENT)
    public List<ComplaintDto.Row> mine(Authentication auth) {
        return service.mine(auth.getName());
    }

    @PostMapping("/api/student/complaints")
    @PreAuthorize(STUDENT)
    public ResponseEntity<ComplaintDto.Detail> submit(@Valid @RequestBody ComplaintDto.Submit request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.submit(auth.getName(), request));
    }

    @GetMapping("/api/student/complaints/{id}")
    @PreAuthorize(STUDENT)
    public ComplaintDto.Detail myDetail(@PathVariable Long id, Authentication auth) {
        return service.myDetail(auth.getName(), id);
    }

    @PostMapping("/api/student/complaints/{id}/comment")
    @PreAuthorize(STUDENT)
    public ComplaintDto.Detail studentComment(@PathVariable Long id, @Valid @RequestBody ComplaintDto.Message request, Authentication auth) {
        return service.studentComment(auth.getName(), id, request.message());
    }

    @PostMapping("/api/student/complaints/{id}/withdraw")
    @PreAuthorize(STUDENT)
    public ComplaintDto.Detail withdraw(@PathVariable Long id, Authentication auth) {
        return service.withdraw(auth.getName(), id);
    }

    // ---------- administration ----------

    @GetMapping("/api/admin/academic/complaint-rules")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Rules rules() {
        return service.rulesView();
    }

    @PutMapping("/api/admin/academic/complaint-rules")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Rules updateRules(@Valid @RequestBody ComplaintDto.Rules request) {
        return service.updateRules(request);
    }

    @GetMapping("/api/admin/academic/complaints")
    @PreAuthorize(ADMIN)
    public List<ComplaintDto.Row> list(@RequestParam(required = false) String status) {
        return service.list(status);
    }

    @GetMapping("/api/admin/academic/complaints/{id}")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Detail detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @PostMapping("/api/admin/academic/complaints/{id}/take")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Detail take(@PathVariable Long id, Authentication auth) {
        return service.take(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/complaints/{id}/comment")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Detail comment(@PathVariable Long id, @Valid @RequestBody ComplaintDto.Message request, Authentication auth) {
        return service.agentComment(id, auth.getName(), request.message());
    }

    @PostMapping("/api/admin/academic/complaints/{id}/accept")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Detail accept(@PathVariable Long id, @Valid @RequestBody ComplaintDto.Message request, Authentication auth) {
        return service.accept(id, auth.getName(), request.message());
    }

    @PostMapping("/api/admin/academic/complaints/{id}/reject")
    @PreAuthorize(ADMIN)
    public ComplaintDto.Detail reject(@PathVariable Long id, @Valid @RequestBody ComplaintDto.Message request, Authentication auth) {
        return service.reject(id, auth.getName(), request.message());
    }
}