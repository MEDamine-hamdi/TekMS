package com.edunex.backend.controller;

import com.edunex.backend.exception.AiUnavailableException;
import com.edunex.backend.service.TeacherAssistantService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/professor/assistant")
@PreAuthorize("hasRole('PROFESSOR')")
@RequiredArgsConstructor
public class TeacherAssistantController {

    public record Turn(String role, @Size(max = 4000) String content) {
    }

    public record AskRequest(@NotBlank @Size(max = 1500) String question, @Size(max = 20) List<Turn> history) {
    }

    private final TeacherAssistantService service;

    @PostMapping("/ask")
    public Map<String, String> ask(@Valid @RequestBody AskRequest request, Authentication auth) {
        List<TeacherAssistantService.Turn> history = request.history() == null ? List.of()
                : request.history().stream().map(t -> new TeacherAssistantService.Turn(t.role(), t.content())).toList();
        return Map.of("answer", service.ask(auth.getName(), request.question(), history));
    }

    @ExceptionHandler(AiUnavailableException.class)
    public ResponseEntity<Map<String, String>> unavailable(AiUnavailableException e) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", e.getMessage()));
    }
}