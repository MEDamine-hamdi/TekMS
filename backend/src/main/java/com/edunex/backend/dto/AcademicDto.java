package com.edunex.backend.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class AcademicDto {

    private AcademicDto() {
    }

    public record Rules(double gradingScale, double basketThreshold, double subjectThreshold, double semesterThreshold,
                        double annualThreshold, @NotBlank String semesterMethod, @NotBlank String annualMethod,
                        double annualWeightS1, double annualWeightS2, boolean compensationBetweenBaskets, Double basketFloor,
                        boolean compensationBetweenSemesters, @NotBlank String creditRule, @NotBlank String missingGradePolicy,
                        boolean allowSubjectInSeveralBaskets, int decimals) {
    }

    public record WeightItem(@NotBlank String evaluationType, double weight) {
    }

    public record SubjectWeights(Long subjectId, String subjectName, String subjectCode, List<WeightItem> weights) {
    }

    public record WeightsView(List<WeightItem> defaults, List<SubjectWeights> subjects) {
    }

    public record SetWeights(Long subjectId, @NotNull @Size(max = 10) @Valid List<WeightItem> weights) {
    }

    public record SubjectOption(Long id, String name, String code) {
    }

    public record ClassOption(Long id, String name, String level, String academicYear, List<SubjectOption> subjects) {
    }

    public record BasketSubjectInput(@NotNull Long subjectId, @NotNull @DecimalMin("0.01") Double coefficient,
                                     @NotNull @Min(0) @Max(60) Integer credits) {
    }

    public record BasketSave(@NotBlank @Size(max = 150) String name, @Size(max = 500) String description, @NotNull Long classId,
                             @NotBlank String semester, Double thresholdOverride,
                             @NotEmpty @Size(max = 40) @Valid List<BasketSubjectInput> subjects) {
    }

    public record BasketSubjectView(Long subjectId, String name, String code, double coefficient, int credits) {
    }

    public record BasketView(Long id, String name, String description, Long classId, String className, String level,
                             String academicYear, String semester, Double thresholdOverride, double threshold,
                             double totalCoefficient, int totalCredits, List<BasketSubjectView> subjects) {
    }
}