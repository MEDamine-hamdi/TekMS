package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicDto;
import com.edunex.backend.entity.AcademicRules;
import com.edunex.backend.entity.AssessmentWeight;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.enums.EvaluationType;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AcademicRulesRepository;
import com.edunex.backend.repository.AssessmentWeightRepository;
import com.edunex.backend.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The academic rules and the evaluation weights of the institution. */
@Service
@RequiredArgsConstructor
public class AcademicRulesService {

    private static final Set<String> SEMESTER_METHODS = Set.of("COEFFICIENT", "CREDIT");
    private static final Set<String> ANNUAL_METHODS = Set.of("EQUAL", "CREDIT", "CUSTOM");
    private static final Set<String> CREDIT_RULES = Set.of("BASKET_VALIDATED", "SUBJECT_THRESHOLD", "SEMESTER_VALIDATED");
    private static final Set<String> MISSING = Set.of("PENDING", "ZERO");

    private final AcademicRulesRepository rules;
    private final AssessmentWeightRepository weights;
    private final SubjectRepository subjects;

    /** The rules of the current institution (created with the neutral defaults on first use). */
    @Transactional
    public AcademicRules get() {
        return rules.findAll().stream().findFirst().orElseGet(() -> rules.save(new AcademicRules()));
    }

    @Transactional
    public AcademicDto.Rules view() {
        return toDto(get());
    }

    @Transactional
    public AcademicDto.Rules update(AcademicDto.Rules r) {
        if (r.gradingScale() < 1 || r.gradingScale() > 100) {
            throw new BadRequestException("The grading scale must be between 1 and 100");
        }
        double max = r.gradingScale();
        for (double t : new double[]{r.basketThreshold(), r.subjectThreshold(), r.semesterThreshold(), r.annualThreshold()}) {
            if (t < 0 || t > max) {
                throw new BadRequestException("A threshold must be between 0 and the grading scale");
            }
        }
        if (r.basketFloor() != null && (r.basketFloor() < 0 || r.basketFloor() > max)) {
            throw new BadRequestException("The basket floor must be between 0 and the grading scale");
        }
        if (!SEMESTER_METHODS.contains(r.semesterMethod()) || !ANNUAL_METHODS.contains(r.annualMethod())
                || !CREDIT_RULES.contains(r.creditRule()) || !MISSING.contains(r.missingGradePolicy())) {
            throw new BadRequestException("Unknown calculation method");
        }
        if (r.annualWeightS1() < 0 || r.annualWeightS2() < 0 || (r.annualMethod().equals("CUSTOM") && r.annualWeightS1() + r.annualWeightS2() <= 0)) {
            throw new BadRequestException("Invalid semester weights");
        }
        if (r.decimals() < 0 || r.decimals() > 4) {
            throw new BadRequestException("Decimals must be between 0 and 4");
        }
        AcademicRules e = get();
        e.setGradingScale(r.gradingScale());
        e.setBasketThreshold(r.basketThreshold());
        e.setSubjectThreshold(r.subjectThreshold());
        e.setSemesterThreshold(r.semesterThreshold());
        e.setAnnualThreshold(r.annualThreshold());
        e.setSemesterMethod(r.semesterMethod());
        e.setAnnualMethod(r.annualMethod());
        e.setAnnualWeightS1(r.annualWeightS1());
        e.setAnnualWeightS2(r.annualWeightS2());
        e.setCompensationBetweenBaskets(r.compensationBetweenBaskets());
        e.setBasketFloor(r.basketFloor());
        e.setCompensationBetweenSemesters(r.compensationBetweenSemesters());
        e.setCreditRule(r.creditRule());
        e.setMissingGradePolicy(r.missingGradePolicy());
        e.setAllowSubjectInSeveralBaskets(r.allowSubjectInSeveralBaskets());
        e.setDecimals(r.decimals());
        return toDto(e);
    }

    // ---------- evaluation weights ----------

    @Transactional(readOnly = true)
    public AcademicDto.WeightsView weights() {
        List<AssessmentWeight> all = weights.findAll();
        List<AcademicDto.WeightItem> defaults = items(all.stream().filter(w -> w.getSubjectId() == null).toList());
        Map<Long, List<AssessmentWeight>> bySubject = all.stream().filter(w -> w.getSubjectId() != null)
                .collect(Collectors.groupingBy(AssessmentWeight::getSubjectId));
        Map<Long, Subject> names = subjects.findAllById(bySubject.keySet()).stream().collect(Collectors.toMap(Subject::getId, s -> s));
        List<AcademicDto.SubjectWeights> list = new ArrayList<>();
        for (Map.Entry<Long, List<AssessmentWeight>> e : bySubject.entrySet()) {
            Subject s = names.get(e.getKey());
            if (s != null) {
                list.add(new AcademicDto.SubjectWeights(s.getId(), s.getName(), s.getCode(), items(e.getValue())));
            }
        }
        list.sort(Comparator.comparing(AcademicDto.SubjectWeights::subjectName));
        return new AcademicDto.WeightsView(defaults, list);
    }

    @Transactional
    public AcademicDto.WeightsView setWeights(AcademicDto.SetWeights req) {
        if (req.subjectId() != null) {
            subjects.findById(req.subjectId()).orElseThrow(() -> new ResourceNotFoundException("Subject not found"));
        }
        Map<String, Double> clean = new java.util.LinkedHashMap<>();
        for (AcademicDto.WeightItem item : req.weights()) {
            try {
                EvaluationType.valueOf(item.evaluationType());
            } catch (IllegalArgumentException e) {
                throw new BadRequestException("Unknown evaluation type: " + item.evaluationType());
            }
            if (item.weight() < 0 || item.weight() > 100) {
                throw new BadRequestException("A weight must be between 0 and 100");
            }
            if (clean.put(item.evaluationType(), item.weight()) != null) {
                throw new BadRequestException("An evaluation type appears twice");
            }
        }
        if (clean.values().stream().noneMatch(v -> v > 0)) {
            throw new BadRequestException("At least one evaluation type needs a weight above 0");
        }
        if (req.subjectId() == null) {
            weights.deleteBySubjectIdIsNull();
        } else {
            weights.deleteBySubjectId(req.subjectId());
        }
        weights.flush();
        for (Map.Entry<String, Double> e : clean.entrySet()) {
            if (e.getValue() > 0) {
                AssessmentWeight w = new AssessmentWeight();
                w.setSubjectId(req.subjectId());
                w.setEvaluationType(e.getKey());
                w.setWeight(e.getValue());
                weights.save(w);
            }
        }
        return weights();
    }

    @Transactional
    public AcademicDto.WeightsView clearWeights(Long subjectId) {
        weights.deleteBySubjectId(subjectId);
        return weights();
    }

    private static List<AcademicDto.WeightItem> items(List<AssessmentWeight> list) {
        List<String> order = Arrays.stream(EvaluationType.values()).map(Enum::name).toList();
        return list.stream().sorted(Comparator.comparingInt(w -> order.indexOf(w.getEvaluationType())))
                .map(w -> new AcademicDto.WeightItem(w.getEvaluationType(), w.getWeight())).toList();
    }

    private static AcademicDto.Rules toDto(AcademicRules e) {
        return new AcademicDto.Rules(e.getGradingScale(), e.getBasketThreshold(), e.getSubjectThreshold(), e.getSemesterThreshold(),
                e.getAnnualThreshold(), e.getSemesterMethod(), e.getAnnualMethod(), e.getAnnualWeightS1(), e.getAnnualWeightS2(),
                e.isCompensationBetweenBaskets(), e.getBasketFloor(), e.isCompensationBetweenSemesters(), e.getCreditRule(),
                e.getMissingGradePolicy(), e.isAllowSubjectInSeveralBaskets(), e.getDecimals());
    }
}