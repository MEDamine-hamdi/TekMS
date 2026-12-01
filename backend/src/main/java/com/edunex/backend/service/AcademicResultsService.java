package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.entity.AcademicRules;
import com.edunex.backend.entity.AssessmentWeight;
import com.edunex.backend.entity.Basket;
import com.edunex.backend.entity.BasketSubject;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.Enrollment;
import com.edunex.backend.entity.Grade;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.EnrollmentStatus;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AcademicAuditRepository;
import com.edunex.backend.repository.AssessmentWeightRepository;
import com.edunex.backend.repository.BasketRepository;
import com.edunex.backend.repository.BasketSubjectRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.EnrollmentRepository;
import com.edunex.backend.repository.GradeRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.SubjectRepository;
import com.edunex.backend.repository.UserRepository;
import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.BasketIn;
import com.edunex.backend.service.AcademicCalculator.GradeIn;
import com.edunex.backend.service.AcademicCalculator.Rules;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectIn;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Calculates the results of a class, freezes them, and carries them through deliberation to publication. */
@Service
@RequiredArgsConstructor
public class AcademicResultsService {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final Set<String> LOCKED = Set.of("PENDING_DELIBERATION", "APPROVED", "PUBLISHED");

    private record Computation(SchoolClass schoolClass, Rules rules, Map<Long, Student> students, Map<Long, SemesterResult> results) {
    }

    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final BasketRepository baskets;
    private final BasketSubjectRepository basketSubjects;
    private final AssessmentWeightRepository weights;
    private final SubjectRepository subjectRepository;
    private final SchoolClassRepository classRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final GradeRepository gradeRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final AcademicRulesService rulesService;
    private final AcademicAuditService audit;
    private final AcademicAuditRepository auditRepository;
    private final NotificationService notificationService;

    // ====================================================== administration

    @Transactional(readOnly = true)
    public AcademicResultsDto.ResultsView get(Long classId, String semester) {
        String sem = semester(semester);
        SchoolClass c = schoolClass(classId);
        ClassResult cr = classResults.findByClassIdAndSemester(classId, sem).orElse(null);
        if (cr == null) {
            return new AcademicResultsDto.ResultsView(status(c, sem, null, 0), List.of());
        }
        List<StudentResult> list = studentResults.findByClassResultId(cr.getId());
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(StudentResult::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, s -> s));
        List<AcademicResultsDto.StudentRow> rows = new ArrayList<>();
        for (StudentResult sr : list) {
            Student s = students.get(sr.getStudentId());
            if (s == null) {
                continue;
            }
            SemesterResult res = parse(sr.getDetails());
            rows.add(new AcademicResultsDto.StudentRow(s.getId(), name(s), s.getStudentNumber(), sr.getSemesterAverage(), sr.getStatus(),
                    sr.getCreditsObtained(), sr.getCreditsTotal(),
                    res.baskets().stream().map(b -> new AcademicResultsDto.BasketCell(b.id(), b.name(), b.average(), b.status())).toList()));
        }
        rows.sort(Comparator.comparing(AcademicResultsDto.StudentRow::name));
        return new AcademicResultsDto.ResultsView(status(c, sem, cr, rows.size()), rows);
    }

    @Transactional(readOnly = true)
    public AcademicResultsDto.Detail detail(Long classId, String semester, Long studentId) {
        String sem = semester(semester);
        ClassResult cr = classResults.findByClassIdAndSemester(classId, sem).orElseThrow(() -> new ResourceNotFoundException("No results calculated yet"));
        StudentResult sr = studentResults.findByClassResultIdAndStudentId(cr.getId(), studentId).orElseThrow(() -> new ResourceNotFoundException("Result not found"));
        Student s = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        return new AcademicResultsDto.Detail(name(s), s.getStudentNumber(), cr.getStatus(), parse(sr.getDetails()));
    }

    @Transactional(readOnly = true)
    public List<AcademicResultsDto.AnnualRow> annual(Long classId) {
        schoolClass(classId);
        Rules rules = calcRules(rulesService.get());
        Map<Long, SemesterResult> s1 = snapshots(classId, "S1");
        Map<Long, SemesterResult> s2 = snapshots(classId, "S2");
        Set<Long> ids = new java.util.LinkedHashSet<>(s1.keySet());
        ids.addAll(s2.keySet());
        Map<Long, Student> students = studentRepository.findAllById(ids).stream().collect(Collectors.toMap(Student::getId, s -> s));
        List<AcademicResultsDto.AnnualRow> out = new ArrayList<>();
        for (Long id : ids) {
            Student s = students.get(id);
            if (s == null) {
                continue;
            }
            SemesterResult a = s1.get(id);
            SemesterResult b = s2.get(id);
            AnnualResult y = AcademicCalculator.annual(a, b, rules);
            out.add(new AcademicResultsDto.AnnualRow(id, name(s), s.getStudentNumber(), a == null ? null : a.average(), a == null ? null : a.status(),
                    b == null ? null : b.average(), b == null ? null : b.status(), y.average(), y.status(), y.creditsObtained(), y.creditsTotal(), y.formula()));
        }
        out.sort(Comparator.comparing(AcademicResultsDto.AnnualRow::name));
        return out;
    }

    @Transactional(readOnly = true)
    public List<AcademicResultsDto.AuditRow> auditLog(Long classId, String semester) {
        return auditRepository.findTop50ByClassIdAndSemesterOrderByAtDesc(classId, semester(semester)).stream()
                .map(a -> new AcademicResultsDto.AuditRow(a.getId(), a.getAction(), a.getActor(), a.getDetails(), a.getAt())).toList();
    }

    @Transactional
    public AcademicResultsDto.StatusView calculate(Long classId, String semester, String actor) {
        String sem = semester(semester);
        ClassResult cr = classResults.findByClassIdAndSemester(classId, sem).orElseGet(() -> {
            ClassResult n = new ClassResult();
            n.setClassId(classId);
            n.setSemester(sem);
            return classResults.save(n);
        });
        if (LOCKED.contains(cr.getStatus())) {
            throw new ConflictException("The results are under deliberation, approved or published: reopen them first");
        }
        Computation comp = compute(classId, sem);
        if (comp.results().isEmpty()) {
            throw new BadRequestException("No student is enrolled in this class, or the semester has no basket");
        }
        studentResults.deleteByClassResultId(cr.getId());
        studentResults.flush();
        for (Map.Entry<Long, SemesterResult> e : comp.results().entrySet()) {
            SemesterResult res = e.getValue();
            StudentResult sr = new StudentResult();
            sr.setClassResultId(cr.getId());
            sr.setStudentId(e.getKey());
            sr.setSemesterAverage(res.average());
            sr.setStatus(res.status());
            sr.setCreditsObtained(res.creditsObtained());
            sr.setCreditsTotal(res.creditsTotal());
            sr.setDetails(MAPPER.writeValueAsString(res));
            studentResults.save(sr);
        }
        cr.setStatus("CALCULATED");
        cr.setCalculatedAt(LocalDateTime.now());
        cr.setCalculatedBy(actor(actor));
        cr.setNote(null);
        audit.record(classId, sem, "CALCULATED", actor(actor), comp.results().size() + " étudiants");
        return status(comp.schoolClass(), sem, cr, comp.results().size());
    }

    @Transactional
    public AcademicResultsDto.StatusView submit(Long classId, String semester, String actor) {
        ClassResult cr = existing(classId, semester);
        require(cr, "CALCULATED");
        cr.setStatus("PENDING_DELIBERATION");
        cr.setSubmittedAt(LocalDateTime.now());
        audit.record(classId, cr.getSemester(), "SUBMITTED", actor(actor), "Soumis à la délibération");
        return status(schoolClass(classId), cr.getSemester(), cr, count(cr));
    }

    @Transactional
    public AcademicResultsDto.StatusView approve(Long classId, String semester, String actor) {
        ClassResult cr = existing(classId, semester);
        require(cr, "PENDING_DELIBERATION");
        cr.setStatus("APPROVED");
        cr.setApprovedAt(LocalDateTime.now());
        cr.setApprovedBy(actor(actor));
        audit.record(classId, cr.getSemester(), "APPROVED", actor(actor), "Résultats approuvés");
        return status(schoolClass(classId), cr.getSemester(), cr, count(cr));
    }

    @Transactional
    public AcademicResultsDto.StatusView reject(Long classId, String semester, String actor, String reason) {
        ClassResult cr = existing(classId, semester);
        require(cr, "PENDING_DELIBERATION");
        cr.setStatus("CALCULATED");
        cr.setNote(reason.trim());
        audit.record(classId, cr.getSemester(), "REJECTED", actor(actor), reason.trim());
        return status(schoolClass(classId), cr.getSemester(), cr, count(cr));
    }

    @Transactional
    public AcademicResultsDto.StatusView publish(Long classId, String semester, String actor) {
        ClassResult cr = existing(classId, semester);
        require(cr, "APPROVED");
        cr.setStatus("PUBLISHED");
        cr.setPublishedAt(LocalDateTime.now());
        cr.setPublishedBy(actor(actor));
        audit.record(classId, cr.getSemester(), "PUBLISHED", actor(actor), "Résultats publiés aux étudiants");
        notificationService.notifyClassStudents(classId, NotificationType.NEW_GRADE,
                "Vos résultats du semestre " + cr.getSemester().substring(1) + " sont publiés : consultez « Mes résultats ».");
        return status(schoolClass(classId), cr.getSemester(), cr, count(cr));
    }

    @Transactional
    public AcademicResultsDto.StatusView reopen(Long classId, String semester, String actor, String reason) {
        ClassResult cr = existing(classId, semester);
        if (!"APPROVED".equals(cr.getStatus()) && !"PUBLISHED".equals(cr.getStatus())) {
            throw new ConflictException("Only approved or published results can be reopened");
        }
        String was = cr.getStatus();
        cr.setStatus("CALCULATED");
        cr.setNote("Rouvert : " + reason.trim());
        cr.setApprovedAt(null);
        cr.setApprovedBy(null);
        cr.setPublishedAt(null);
        cr.setPublishedBy(null);
        audit.record(classId, cr.getSemester(), "REOPENED", actor(actor), "Depuis " + was + " : " + reason.trim());
        return status(schoolClass(classId), cr.getSemester(), cr, count(cr));
    }

    // ====================================================== the student: published results only

    @Transactional(readOnly = true)
    public List<AcademicResultsDto.StudentYear> mine(String email) {
        User u = userRepository.findByEmail(email).filter(x -> x instanceof Student).orElseThrow(() -> new AccessDeniedException("Student account required"));
        Rules rules = calcRules(rulesService.get());
        Map<Long, Map<String, SemesterResult>> byClass = new LinkedHashMap<>();
        for (StudentResult sr : studentResults.findByStudentId(u.getId())) {
            ClassResult cr = classResults.findById(sr.getClassResultId()).orElse(null);
            if (cr == null || !"PUBLISHED".equals(cr.getStatus())) {
                continue;
            }
            byClass.computeIfAbsent(cr.getClassId(), k -> new HashMap<>()).put(cr.getSemester(), parse(sr.getDetails()));
        }
        List<AcademicResultsDto.StudentYear> out = new ArrayList<>();
        for (Map.Entry<Long, Map<String, SemesterResult>> e : byClass.entrySet()) {
            SchoolClass c = classRepository.findById(e.getKey()).orElse(null);
            if (c == null) {
                continue;
            }
            SemesterResult s1 = e.getValue().get("S1");
            SemesterResult s2 = e.getValue().get("S2");
            out.add(new AcademicResultsDto.StudentYear(c.getId(), c.getName(), c.getAcademicYear(), s1, s2,
                    s1 != null && s2 != null ? AcademicCalculator.annual(s1, s2, rules) : null));
        }
        out.sort(Comparator.comparing(AcademicResultsDto.StudentYear::academicYear).reversed());
        return out;
    }

    // ====================================================== the calculation inputs

    public record Adjustment(String component, double value) {
    }

    /** The semester results of the class if the given retake grades replaced the examination component (see RetakeService). */
    @Transactional(readOnly = true)
    public Map<Long, SemesterResult> recalculateWithRetakes(Long classId, String semester, Map<Long, Map<Long, Adjustment>> adjustments) {
        return compute(classId, semester(semester), adjustments).results();
    }

    private static List<GradeIn> adjust(Map<Long, Map<Long, Adjustment>> adjustments, Long studentId, Long subjectId,
                                        Map<String, Double> weights, List<GradeIn> original) {
        Adjustment a = adjustments.getOrDefault(studentId, Map.of()).get(subjectId);
        if (a == null) {
            return original;
        }
        List<GradeIn> out = new ArrayList<>();
        boolean replaced = false;
        for (GradeIn g : original) {
            if (g.type().equals(a.component())) {
                if (!replaced) {
                    out.add(new GradeIn(g.type(), a.value()));
                    replaced = true;
                }
            } else {
                out.add(g);
            }
        }
        if (replaced) {
            return out;
        }
        // the subject has no such component: the retake grade stands for the whole subject
        java.util.Set<String> types = new java.util.LinkedHashSet<>();
        weights.forEach((k, v) -> {
            if (v != null && v > 0) {
                types.add(k);
            }
        });
        if (types.isEmpty()) {
            original.forEach(g -> types.add(g.type()));
        }
        if (types.isEmpty()) {
            types.add(a.component());
        }
        List<GradeIn> all = new ArrayList<>();
        for (String type : types) {
            all.add(new GradeIn(type, a.value()));
        }
        return all;
    }

    private Computation compute(Long classId, String semester) {
        return compute(classId, semester, Map.of());
    }

    private Computation compute(Long classId, String semester, Map<Long, Map<Long, Adjustment>> adjustments) {
        SchoolClass c = schoolClass(classId);
        AcademicRules entity = rulesService.get();
        Rules rules = calcRules(entity);
        List<Basket> bks = baskets.findByClassIdAndSemester(classId, semester);
        if (bks.isEmpty()) {
            throw new BadRequestException("No basket is defined for this class and semester");
        }
        List<BasketSubject> links = basketSubjects.findByBasketIdIn(bks.stream().map(Basket::getId).toList());
        Map<Long, Subject> subjects = subjectRepository.findAllById(links.stream().map(BasketSubject::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, s -> s));

        Map<String, Double> defaults = new LinkedHashMap<>();
        Map<Long, Map<String, Double>> perSubject = new HashMap<>();
        for (AssessmentWeight w : weights.findAll()) {
            if (w.getSubjectId() == null) {
                defaults.put(w.getEvaluationType(), w.getWeight());
            } else {
                perSubject.computeIfAbsent(w.getSubjectId(), k -> new LinkedHashMap<>()).put(w.getEvaluationType(), w.getWeight());
            }
        }

        Map<Long, Student> students = new LinkedHashMap<>();
        for (Enrollment e : enrollmentRepository.findBySchoolClassIdInAndStatus(Set.of(classId), EnrollmentStatus.ACTIVE)) {
            students.putIfAbsent(e.getStudent().getId(), e.getStudent());
        }
        Map<Long, Map<Long, List<GradeIn>>> grades = new HashMap<>();
        for (Long subjectId : subjects.keySet()) {
            for (Grade g : gradeRepository.findBySubjectId(subjectId)) {
                Long sid = g.getStudent().getId();
                if (students.containsKey(sid)) {
                    grades.computeIfAbsent(sid, k -> new HashMap<>()).computeIfAbsent(subjectId, k -> new ArrayList<>())
                            .add(new GradeIn(g.getEvaluationType().name(), g.getValue()));
                }
            }
        }

        Map<Long, SemesterResult> results = new LinkedHashMap<>();
        for (Long studentId : students.keySet()) {
            List<BasketIn> inputs = new ArrayList<>();
            for (Basket b : bks) {
                List<SubjectIn> subs = new ArrayList<>();
                for (BasketSubject bs : links) {
                    Subject s = subjects.get(bs.getSubjectId());
                    if (!bs.getBasketId().equals(b.getId()) || s == null) {
                        continue;
                    }
                    subs.add(new SubjectIn(s.getId(), s.getName(), s.getCode(), bs.getCoefficient(), bs.getCredits(),
                            perSubject.getOrDefault(s.getId(), defaults),
                            adjust(adjustments, studentId, s.getId(), perSubject.getOrDefault(s.getId(), defaults), grades.getOrDefault(studentId, Map.of()).getOrDefault(s.getId(), List.of()))));
                }
                subs.sort(Comparator.comparing(SubjectIn::name));
                inputs.add(new BasketIn(b.getId(), b.getName(), b.getThresholdOverride() != null ? b.getThresholdOverride() : entity.getBasketThreshold(), subs));
            }
            inputs.sort(Comparator.comparing(BasketIn::name));
            results.put(studentId, AcademicCalculator.semester(inputs, rules));
        }
        return new Computation(c, rules, students, results);
    }

    private static Rules calcRules(AcademicRules e) {
        return new Rules(e.getGradingScale(), e.getBasketThreshold(), e.getSubjectThreshold(), e.getSemesterThreshold(), e.getAnnualThreshold(),
                e.getSemesterMethod(), e.getAnnualMethod(), e.getAnnualWeightS1(), e.getAnnualWeightS2(), e.isCompensationBetweenBaskets(),
                e.getBasketFloor(), e.isCompensationBetweenSemesters(), e.getCreditRule(), e.getMissingGradePolicy(), e.getDecimals());
    }

    // ====================================================== helpers

    private Map<Long, SemesterResult> snapshots(Long classId, String semester) {
        Map<Long, SemesterResult> out = new LinkedHashMap<>();
        classResults.findByClassIdAndSemester(classId, semester).ifPresent(cr -> {
            for (StudentResult sr : studentResults.findByClassResultId(cr.getId())) {
                out.put(sr.getStudentId(), parse(sr.getDetails()));
            }
        });
        return out;
    }

    private static SemesterResult parse(String json) {
        return MAPPER.readValue(json, SemesterResult.class);
    }

    private AcademicResultsDto.StatusView status(SchoolClass c, String sem, ClassResult cr, int students) {
        return new AcademicResultsDto.StatusView(c.getId(), c.getName(), c.getAcademicYear(), sem, cr == null ? "DRAFT" : cr.getStatus(),
                cr == null ? null : cr.getCalculatedAt(), cr == null ? null : cr.getCalculatedBy(), cr == null ? null : cr.getSubmittedAt(),
                cr == null ? null : cr.getApprovedAt(), cr == null ? null : cr.getApprovedBy(), cr == null ? null : cr.getPublishedAt(),
                cr == null ? null : cr.getPublishedBy(), cr == null ? null : cr.getNote(), students);
    }

    private int count(ClassResult cr) {
        return studentResults.findByClassResultId(cr.getId()).size();
    }

    private ClassResult existing(Long classId, String semester) {
        return classResults.findByClassIdAndSemester(classId, semester(semester)).orElseThrow(() -> new ResourceNotFoundException("No results calculated yet"));
    }

    private static void require(ClassResult cr, String expected) {
        if (!expected.equals(cr.getStatus())) {
            throw new ConflictException("This action needs the results to be " + expected + " (they are " + cr.getStatus() + ")");
        }
    }

    private static String semester(String s) {
        String v = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
        if (!v.equals("S1") && !v.equals("S2")) {
            throw new BadRequestException("The semester is S1 or S2");
        }
        return v;
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private String actor(String email) {
        return userRepository.findByEmail(email).map(AcademicResultsService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}