package com.edunex.backend.controller;

import com.edunex.backend.dto.TaskDto;
import com.edunex.backend.service.StaffTaskService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class StaffTaskController {

    private static final String ADMIN = "hasRole('ADMIN_AGENT') and hasAuthority('TASKS_MANAGE')";

    private final StaffTaskService service;

    @GetMapping("/api/admin/tasks/available")
    @PreAuthorize(ADMIN)
    public List<TaskDto.ProfAvail> available(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime start,
                                             @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.TIME) LocalTime end) {
        return service.available(date, start, end);
    }

    @GetMapping("/api/admin/tasks")
    @PreAuthorize(ADMIN)
    public List<TaskDto.TaskRow> list(@RequestParam(required = false) String status) {
        return service.adminList(status);
    }

    @PostMapping("/api/admin/tasks")
    @PreAuthorize(ADMIN)
    public ResponseEntity<List<TaskDto.TaskRow>> create(@Valid @RequestBody TaskDto.CreateTask request, Authentication auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, auth.getName()));
    }

    @PostMapping("/api/admin/tasks/{id}/cancel")
    @PreAuthorize(ADMIN)
    public TaskDto.TaskRow cancel(@PathVariable Long id, @Valid @RequestBody TaskDto.CancelRequest request) {
        return service.cancel(id, request.reason());
    }

    @GetMapping("/api/professor/tasks")
    @PreAuthorize("hasRole('PROFESSOR')")
    public List<TaskDto.TaskRow> mine(Authentication auth) {
        return service.mine(auth.getName());
    }

    @PostMapping("/api/professor/tasks/{id}/start")
    @PreAuthorize("hasRole('PROFESSOR')")
    public TaskDto.TaskRow start(@PathVariable Long id, Authentication auth) {
        return service.start(auth.getName(), id);
    }

    @PostMapping("/api/professor/tasks/{id}/complete")
    @PreAuthorize("hasRole('PROFESSOR')")
    public TaskDto.TaskRow complete(@PathVariable Long id, @Valid @RequestBody TaskDto.NoteRequest request, Authentication auth) {
        return service.complete(auth.getName(), id, request.note());
    }
}