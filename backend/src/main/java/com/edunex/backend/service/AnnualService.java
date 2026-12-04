package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.dto.AnnualDto;
import com.edunex.backend.entity.AnnualResultSet;
import com.edunex.backend.entity.AnnualStudentResult;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.ExamSession;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.SessionResult;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AcademicAuditRepository;
import com.edunex.backend.repository.AnnualResultSetRepository;
import com.edunex.backend.repository.AnnualStudentResultRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.ExamSessionRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.SessionResultRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.UserRepository;
import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Annual results of a class: calculated from the effective semester results, then deliberated and published. */
@Service
@RequiredArgsConstructor
public class AnnualService {

    public record Stored(SemesterResult s1, SemesterResult s2, AnnualResult annual) {
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String YEAR = "YEAR";

    private final AnnualResultSetRepository sets;
    private final AnnualStudentResultRepository rows;
    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final ExamSessionRepository sessions;
    private final SessionResultRepository sessionResults;
    private final StudentRepository studentRepository;
    private final SchoolClassRepository classRepository;
    private final UserRepository userRepository;
    private final AcademicRulesService rulesService;
    private final AcademicAuditService audit;
    private final AcademicAuditRepository auditRepository;
    private final NotificationService notifications;

    // ====================================================== administration

    @Transactional(readOnly = true)
    public AnnualDto.View get(Long classId) {
        SchoolClass c = schoolClass(classId);
        AnnualResultSet set = sets.findByClassId(classId).orElse(null);
        if (set == null) {
            return new AnnualDto.View(status(c, null, 0), List.of());
        }
        List<AnnualStudentResult> list = rows.findBySetId(set.getId());
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(AnnualStudentResult::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, s -> s));
        List<AnnualDto.Row> out = new ArrayList<>();
        for (AnnualStudentResult r : list) {
            Student s = students.get(r.getStudentId());
            if (s == null) {
                continue;
            }
            Stored d = parse(r.getDetails());
            out.add(new AnnualDto.Row(s.getId(), name(s), s.getStudentNumber(), d.s1() == null ? null : d.s1().average(), d.s1() == null ? null : d.s1().status(),
                    d.s2() == null ? null : d.s2().average(), d.s2() == null ? null : d.s2().status(), r.getAnnualAverage(), r.getStatus(),
                    r.getCreditsObtained(), r.getCreditsTotal()));
        }
        out.sort(Comparator.comparing(AnnualDto.Row::name));
        return new AnnualDto.View(status(c, set, out.size()), out);
    }

    @Transactional(readOnly = true)
    public AnnualDto.Detail detail(Long classId, Long studentId) {
        AnnualResultSet set = sets.findByClassId(classId).orElseThrow(() -> new ResourceNotFoundException("No annual results calculated yet"));
        AnnualStudentResult r = rows.findBySetIdAndStudentId(set.getId(), studentId).orElseThrow(() -> new ResourceNotFoundException("Result not found"));
        Student s = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        Stored d = parse(r.getDetails());
        return new AnnualDto.Detail(name(s), s.getStudentNumber(), set.getStatus(), d.s1(), d.s2(), d.annual());
    }

    @Transactional(readOnly = true)
    public List<AcademicResultsDto.AuditRow> auditLog(Long classId) {
        return auditRepository.findTop50ByClassIdAndSemesterOrderByAtDesc(classId, YEAR).stream()
                .map(a -> new AcademicResultsDto.AuditRow(a.getId(), a.getAction(), a.getActor(), a.getDetails(), a.getAt())).toList();
    }

    @Transactional
    public AnnualDto.StatusView calculate(Long classId, String actor) {
        SchoolClass c = schoolClass(classId);
        AnnualResultSet set = sets.findByClassId(classId).orElseGet(() -> {
            AnnualResultSet n = new AnnualResultSet();
            n.setClassId(classId);
            return sets.save(n);
        });
        if (!"DRAFT".equals(set.getStatus()) && !"CALCULATED".equals(set.getStatus())) {
            throw new ConflictException("The annual results are under deliberation, approved or published: reopen them first");
        }
        for (String semester : List.of("S1", "S2")) {
            for (ExamSession s : sessions.findByClassIdAndSemesterOrderByStartDateDesc(classId, semester)) {
                if ("RETAKE".equals(s.getType()) && ("SCHEDULED".equals(s.getStatus()) || "COMPLETED".equals(s.getStatus()) || "PENDING_DELIBERATION".equals(s.getStatus()))) {
                    throw new ConflictException("A retake session of " + semester + " is not finished yet: approve its results first");
                }
            }
        }
        Map<Long, SemesterResult> s1 = effective(classId, "S1");
        Map<Long, SemesterResult> s2 = effective(classId, "S2");
        if (s1 == null || s2 == null) {
            throw new ConflictException("Both semesters must be approved first");
        }
        AcademicCalculator.Rules rules = AcademicResultsService.calcRules(rulesService.get());
        Set<Long> ids = new LinkedHashSet<>(s1.keySet());
        ids.addAll(s2.keySet());
        rows.deleteBySetId(set.getId());
        rows.flush();
        for (Long id : ids) {
            SemesterResult a = s1.get(id);
            SemesterResult b = s2.get(id);
            AnnualResult y = AcademicCalculator.annual(a, b, rules);
            AnnualStudentResult r = new AnnualStudentResult();
            r.setSetId(set.getId());
            r.setStudentId(id);
            r.setAnnualAverage(y.average());
            r.setStatus(y.status());
            r.setCreditsObtained(y.creditsObtained());
            r.setCreditsTotal(y.creditsTotal());
            r.setDetails(MAPPER.writeValueAsString(new Stored(a, b, y)));
            rows.save(r);
        }
        set.setStatus("CALCULATED");
        set.setCalculatedAt(LocalDateTime.now());
        set.setCalculatedBy(actorName(actor));
        set.setNote(null);
        audit.record(classId, YEAR, "CALCULATED", actorName(actor), ids.size() + " étudiants");
        return status(c, set, ids.size());
    }

    @Transactional
    public AnnualDto.StatusView submit(Long classId, String actor) {
        AnnualResultSet set = existing(classId);
        require(set, "CALCULATED");
        set.setStatus("PENDING_DELIBERATION");
        set.setSubmittedAt(LocalDateTime.now());
        audit.record(classId, YEAR, "SUBMITTED", actorName(actor), "Soumis à la délibération annuelle");
        return status(schoolClass(classId), set, rows.findBySetId(set.getId()).size());
    }

    @Transactional
    public AnnualDto.StatusView approve(Long classId, String actor) {
        AnnualResultSet set = existing(classId);
        require(set, "PENDING_DELIBERATION");
        set.setStatus("APPROVED");
        set.setApprovedAt(LocalDateTime.now());
        set.setApprovedBy(actorName(actor));
        audit.record(classId, YEAR, "APPROVED", actorName(actor), "Résultats annuels approuvés");
        return status(schoolClass(classId), set, rows.findBySetId(set.getId()).size());
    }

    @Transactional
    public AnnualDto.StatusView reject(Long classId, String actor, String reason) {
        AnnualResultSet set = existing(classId);
        require(set, "PENDING_DELIBERATION");
        set.setStatus("CALCULATED");
        set.setNote(reason.trim());
        audit.record(classId, YEAR, "REJECTED", actorName(actor), reason.trim());
        return status(schoolClass(classId), set, rows.findBySetId(set.getId()).size());
    }

    @Transactional
    public AnnualDto.StatusView publish(Long classId, String actor) {
        AnnualResultSet set = existing(classId);
        require(set, "APPROVED");
        set.setStatus("PUBLISHED");
        set.setPublishedAt(LocalDateTime.now());
        set.setPublishedBy(actorName(actor));
        audit.record(classId, YEAR, "PUBLISHED", actorName(actor), "Résultats annuels publiés aux étudiants");
        notifications.notifyClassStudents(classId, NotificationType.NEW_GRADE, "Vos résultats annuels sont publiés : consultez « Résultats annuels ».");
        return status(schoolClass(classId), set, rows.findBySetId(set.getId()).size());
    }

    @Transactional
    public AnnualDto.StatusView reopen(Long classId, String actor, String reason) {
        AnnualResultSet set = existing(classId);
        if (!"APPROVED".equals(set.getStatus()) && !"PUBLISHED".equals(set.getStatus())) {
            throw new ConflictException("Only approved or published results can be reopened");
        }
        ProgressionGuard.assertNotLocked(classId);
        String was = set.getStatus();
        set.setStatus("CALCULATED");
        set.setNote("Rouvert : " + reason.trim());
        set.setApprovedAt(null);
        set.setApprovedBy(null);
        set.setPublishedAt(null);
        set.setPublishedBy(null);
        audit.record(classId, YEAR, "REOPENED", actorName(actor), "Depuis " + was + " : " + reason.trim());
        return status(schoolClass(classId), set, rows.findBySetId(set.getId()).size());
    }

    // ====================================================== the student: published only

    @Transactional(readOnly = true)
    public List<AnnualDto.StudentAnnual> mine(String email) {
        User u = userRepository.findByEmail(email).filter(x -> x instanceof Student).orElseThrow(() -> new AccessDeniedException("Student account required"));
        List<AnnualDto.StudentAnnual> out = new ArrayList<>();
        for (AnnualStudentResult r : rows.findByStudentId(u.getId())) {
            AnnualResultSet set = sets.findById(r.getSetId()).orElse(null);
            if (set == null || !"PUBLISHED".equals(set.getStatus())) {
                continue;
            }
            SchoolClass c = classRepository.findById(set.getClassId()).orElse(null);
            if (c == null) {
                continue;
            }
            Stored d = parse(r.getDetails());
            out.add(new AnnualDto.StudentAnnual(c.getId(), c.getName(), c.getAcademicYear(), d.s1(), d.s2(), d.annual()));
        }
        out.sort(Comparator.comparing(AnnualDto.StudentAnnual::academicYear).reversed());
        return out;
    }

    // ====================================================== helpers

    /** The semester result of each student: the retake result when an approved or published retake session exists. Null if the semester is not approved. */
    private Map<Long, SemesterResult> effective(Long classId, String semester) {
        ClassResult cr = classResults.findByClassIdAndSemester(classId, semester).orElse(null);
        if (cr == null || (!"APPROVED".equals(cr.getStatus()) && !"PUBLISHED".equals(cr.getStatus()))) {
            return null;
        }
        Map<Long, SemesterResult> base = new LinkedHashMap<>();
        for (StudentResult sr : studentResults.findByClassResultId(cr.getId())) {
            base.put(sr.getStudentId(), parse(sr.getDetails(), SemesterResult.class));
        }
        List<Map<Long, SemesterResult>> overrides = new ArrayList<>();
        for (ExamSession s : sessions.findByClassIdAndSemesterOrderByStartDateDesc(classId, semester)) {
            if (!"RETAKE".equals(s.getType()) || (!"APPROVED".equals(s.getStatus()) && !"PUBLISHED".equals(s.getStatus()))) {
                continue;
            }
            Map<Long, SemesterResult> m = new LinkedHashMap<>();
            for (SessionResult r : sessionResults.findBySessionId(s.getId())) {
                m.put(r.getStudentId(), parse(r.getDetails(), SemesterResult.class));
            }
            overrides.add(m);
        }
        return overlay(base, overrides);
    }

    /** The most recent session wins for each student. */
    static Map<Long, SemesterResult> overlay(Map<Long, SemesterResult> base, List<Map<Long, SemesterResult>> latestFirst) {
        Map<Long, SemesterResult> out = new LinkedHashMap<>(base);
        Set<Long> done = new HashSet<>();
        for (Map<Long, SemesterResult> m : latestFirst) {
            for (Map.Entry<Long, SemesterResult> e : m.entrySet()) {
                if (done.add(e.getKey())) {
                    out.put(e.getKey(), e.getValue());
                }
            }
        }
        return out;
    }

    private static Stored parse(String json) {
        return MAPPER.readValue(json, Stored.class);
    }

    private static <T> T parse(String json, Class<T> type) {
        return MAPPER.readValue(json, type);
    }

    private AnnualDto.StatusView status(SchoolClass c, AnnualResultSet s, int students) {
        return new AnnualDto.StatusView(c.getId(), c.getName(), c.getAcademicYear(), s == null ? "DRAFT" : s.getStatus(), s == null ? null : s.getCalculatedAt(),
                s == null ? null : s.getCalculatedBy(), s == null ? null : s.getSubmittedAt(), s == null ? null : s.getApprovedAt(), s == null ? null : s.getApprovedBy(),
                s == null ? null : s.getPublishedAt(), s == null ? null : s.getPublishedBy(), s == null ? null : s.getNote(), students);
    }

    private AnnualResultSet existing(Long classId) {
        return sets.findByClassId(classId).orElseThrow(() -> new ResourceNotFoundException("No annual results calculated yet"));
    }

    private static void require(AnnualResultSet set, String expected) {
        if (!expected.equals(set.getStatus())) {
            throw new ConflictException("This action needs the results to be " + expected + " (they are " + set.getStatus() + ")");
        }
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private String actorName(String email) {
        return userRepository.findByEmail(email).map(AnnualService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}