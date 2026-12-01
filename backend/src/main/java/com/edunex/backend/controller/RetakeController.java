package com.edunex.backend.controller;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.dto.RetakeDto;
import com.edunex.backend.service.RetakeService;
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
public class RetakeController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')";

    private final RetakeService service;

    @GetMapping("/api/admin/academic/retake-rules")
    @PreAuthorize(ADMIN)
    public RetakeDto.Rules rules() {
        return service.rulesView();
    }

    @PutMapping("/api/admin/academic/retake-rules")
    @PreAuthorize(ADMIN)
    public RetakeDto.Rules updateRules(@Valid @RequestBody RetakeDto.Rules request) {
        return service.updateRules(request);
    }

    @GetMapping("/api/admin/academic/sessions")
    @PreAuthorize(ADMIN)
    public List<RetakeDto.SessionView> list(@RequestParam Long classId, @RequestParam String semester) {
        return service.list(classId, semester);
    }

    @PostMapping("/api/admin/academic/sessions")
    @PreAuthorize(ADMIN)
    public ResponseEntity<RetakeDto.SessionView> create(@Valid @RequestBody RetakeDto.SessionSave request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, auth.getName()));
    }

    @PutMapping("/api/admin/academic/sessions/{id}")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionView update(@PathVariable Long id, @Valid @RequestBody RetakeDto.SessionSave request, Authentication auth) {
        return service.update(id, request, auth.getName());
    }

    @DeleteMapping("/api/admin/academic/sessions/{id}")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> delete(@PathVariable Long id, Authentication auth) {
        service.delete(id, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/admin/academic/sessions/{id}")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @PostMapping("/api/admin/academic/sessions/{id}/generate")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail generate(@PathVariable Long id, Authentication auth) {
        return service.generate(id, auth.getName());
    }

    @PutMapping("/api/admin/academic/sessions/{id}/slots")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail slots(@PathVariable Long id, @Valid @RequestBody RetakeDto.SlotsSave request, Authentication auth) {
        return service.setSlots(id, request, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/publish")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail publish(@PathVariable Long id, Authentication auth) {
        return service.publish(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/close")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail close(@PathVariable Long id, Authentication auth) {
        return service.close(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/publish-results")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail publishResults(@PathVariable Long id, Authentication auth) {
        return service.publishResults(id, auth.getName());
    }

    @PostMapping("/api/admin/academic/sessions/{id}/reopen")
    @PreAuthorize(ADMIN)
    public RetakeDto.SessionDetail reopen(@PathVariable Long id, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        return service.reopen(id, auth.getName(), request.reason());
    }

    @GetMapping("/api/admin/academic/sessions/{id}/history")
    @PreAuthorize(ADMIN)
    public List<RetakeDto.HistoryRow> history(@PathVariable Long id) {
        return service.historyOf(id);
    }

    @GetMapping("/api/admin/academic/sessions/{id}/results")
    @PreAuthorize(ADMIN)
    public List<RetakeDto.ResultRow> results(@PathVariable Long id) {
        return service.results(id);
    }

    @GetMapping("/api/admin/academic/sessions/{id}/results/{studentId}")
    @PreAuthorize(ADMIN)
    public RetakeDto.ResultDetail resultDetail(@PathVariable Long id, @PathVariable Long studentId) {
        return service.resultDetail(id, studentId);
    }

    @PutMapping("/api/admin/academic/retakes/entries/{id}/participation")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> participation(@PathVariable Long id, @Valid @RequestBody RetakeDto.ParticipationRequest request, Authentication auth) {
        service.setParticipation(id, request.participation(), auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/api/admin/academic/retakes/entries/{id}/grade")
    @PreAuthorize(ADMIN)
    public RetakeDto.EntryView correct(@PathVariable Long id, @Valid @RequestBody RetakeDto.CorrectRequest request, Authentication auth) {
        return service.correct(id, request, auth.getName());
    }

    @PostMapping("/api/admin/academic/retakes/slots/{slotId}/validate")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> validate(@PathVariable Long slotId, Authentication auth) {
        service.validateSlot(slotId, auth.getName());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/admin/academic/retakes/slots/{slotId}/return")
    @PreAuthorize(ADMIN)
    public ResponseEntity<Void> returnSlot(@PathVariable Long slotId, @Valid @RequestBody AcademicResultsDto.ReasonRequest request, Authentication auth) {
        service.returnSlot(slotId, auth.getName(), request.reason());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/professor/retakes")
    @PreAuthorize("hasRole('PROFESSOR')")
    public List<RetakeDto.ProfSlot> professorSlots(Authentication auth) {
        return service.professorSlots(auth.getName());
    }

    @PutMapping("/api/professor/retakes/entries/{id}")
    @PreAuthorize("hasRole('PROFESSOR')")
    public RetakeDto.EntryView enter(@PathVariable Long id, @RequestBody RetakeDto.GradeRequest request, Authentication auth) {
        return service.enter(auth.getName(), id, request);
    }

    @PostMapping("/api/professor/retakes/slots/{slotId}/submit")
    @PreAuthorize("hasRole('PROFESSOR')")
    public ResponseEntity<Void> submit(@PathVariable Long slotId, Authentication auth) {
        service.submit(auth.getName(), slotId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/api/student/retake-sessions")
    @PreAuthorize("hasRole('STUDENT')")
    public RetakeDto.StudentRetakes mine(Authentication auth) {
        return service.mine(auth.getName());
    }
}