package com.edunex.backend.controller;

import com.edunex.backend.dto.AcademicDto;
import com.edunex.backend.service.AcademicRulesService;
import com.edunex.backend.service.BasketService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Academic rules, evaluation weights and baskets of the institution. */
@RestController
@RequestMapping("/api/admin/academic")
@PreAuthorize("hasRole('ADMIN_AGENT') and hasAuthority('ACADEMIC_MANAGE')")
@RequiredArgsConstructor
public class AcademicConfigController {

    private final AcademicRulesService rulesService;
    private final BasketService basketService;

    @GetMapping("/rules")
    public AcademicDto.Rules rules() {
        return rulesService.view();
    }

    @PutMapping("/rules")
    public AcademicDto.Rules updateRules(@Valid @RequestBody AcademicDto.Rules request) {
        return rulesService.update(request);
    }

    @GetMapping("/weights")
    public AcademicDto.WeightsView weights() {
        return rulesService.weights();
    }

    @PutMapping("/weights")
    public AcademicDto.WeightsView setWeights(@Valid @RequestBody AcademicDto.SetWeights request) {
        return rulesService.setWeights(request);
    }

    @DeleteMapping("/weights/{subjectId}")
    public AcademicDto.WeightsView clearWeights(@PathVariable Long subjectId) {
        return rulesService.clearWeights(subjectId);
    }

    @GetMapping("/classes")
    public List<AcademicDto.ClassOption> classes() {
        return basketService.classOptions();
    }

    @GetMapping("/baskets")
    public List<AcademicDto.BasketView> baskets(@RequestParam Long classId) {
        return basketService.list(classId);
    }

    @PostMapping("/baskets")
    public ResponseEntity<AcademicDto.BasketView> create(@Valid @RequestBody AcademicDto.BasketSave request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(basketService.create(request));
    }

    @PutMapping("/baskets/{id}")
    public AcademicDto.BasketView update(@PathVariable Long id, @Valid @RequestBody AcademicDto.BasketSave request) {
        return basketService.update(id, request);
    }

    @DeleteMapping("/baskets/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        basketService.delete(id);
        return ResponseEntity.noContent().build();
    }
}