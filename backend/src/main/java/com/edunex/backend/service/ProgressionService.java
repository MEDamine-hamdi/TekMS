package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicResultsDto;
import com.edunex.backend.dto.ProgressionDto;
import com.edunex.backend.entity.AnnualResultSet;
import com.edunex.backend.entity.AnnualStudentResult;
import com.edunex.backend.entity.ProgressionDecision;
import com.edunex.backend.entity.ProgressionRules;
import com.edunex.backend.entity.ProgressionSet;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AcademicAuditRepository;
import com.edunex.backend.repository.AnnualResultSetRepository;
import com.edunex.backend.repository.AnnualStudentResultRepository;
import com.edunex.backend.repository.ProgressionDecisionRepository;
import com.edunex.backend.repository.ProgressionRulesRepository;
import com.edunex.backend.repository.ProgressionSetRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Progression to the next academic year: decided by configurable rules, adjusted by the jury, then deliberated and published. */
@Service
@RequiredArgsConstructor
public class ProgressionService {

    private record Kept(String decision, String reason, String by, LocalDateTime at) {
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final String KEY = "PROG";
    private static final Set<String> JURY = Set.of("PROMOTED", "CONDITIONAL", "REPEAT");

    private final ProgressionRulesRepository rulesRepository;
    private final ProgressionSetRepository sets;
    private final ProgressionDecisionRepository decisions;
    private final AnnualResultSetRepository annualSets;
    private final AnnualStudentResultRepository annualRows;
    private final StudentRepository studentRepository;
    private final SchoolClassRepository classRepository;
    private final UserRepository userRepository;
    private final AcademicAuditService audit;
    private final AcademicAuditRepository auditRepository;
    private final NotificationService notifications;

    // ====================================================== rules

    @Transactional
    public ProgressionRules rules() {
        return rulesRepository.findAll().stream().findFirst().orElseGet(() -> rulesRepository.save(new ProgressionRules()));
    }

    @Transactional
    public ProgressionDto.Rules rulesView() {
        ProgressionRules r = rules();
        return new ProgressionDto.Rules(r.isConditionalEnabled(), r.getMaxMissingCredits(), r.getMinAnnualAverage());
    }

    @Transactional
    public ProgressionDto.Rules updateRules(ProgressionDto.Rules req) {
        if (req.maxMissingCredits() < 0 || req.maxMissingCredits() > 300) {
            throw new BadRequestException("The maximum of missing credits must be between 0 and 300");
        }
        if (req.minAnnualAverage() < 0 || req.minAnnualAverage() > 100) {
            throw new BadRequestException("The minimum annual average must be between 0 and 100");
        }
        ProgressionRules r = rules();
        r.setConditionalEnabled(req.conditionalEnabled());
        r.setMaxMissingCredits(req.maxMissingCredits());
        r.setMinAnnualAverage(req.minAnnualAverage());
        return new ProgressionDto.Rules(r.isConditionalEnabled(), r.getMaxMissingCredits(), r.getMinAnnualAverage());
    }

    // ====================================================== administration

    @Transactional(readOnly = true)
    public ProgressionDto.View get(Long classId) {
        SchoolClass c = schoolClass(classId);
        ProgressionSet set = sets.findByClassId(classId).orElse(null);
        if (set == null) {
            return new ProgressionDto.View(status(c, null, 0), List.of());
        }
        List<ProgressionDecision> list = decisions.findBySetId(set.getId());
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(ProgressionDecision::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, s -> s));
        List<ProgressionDto.Row> rows = new ArrayList<>();
        for (ProgressionDecision d : list) {
            Student s = students.get(d.getStudentId());
            if (s == null) {
                continue;
            }
            rows.add(new ProgressionDto.Row(s.getId(), name(s), s.getStudentNumber(), d.getAnnualAverage(), d.getAnnualStatus(), d.getCreditsObtained(),
                    d.getCreditsTotal(), d.getMissingCredits(), d.getProposed(), d.getOverrideDecision(), d.getFinalDecision(), d.getExplanation(),
                    d.getOverrideReason(), d.getOverriddenBy()));
        }
        rows.sort(Comparator.comparing(ProgressionDto.Row::name));
        return new ProgressionDto.View(status(c, set, rows.size()), rows);
    }

    @Transactional(readOnly = true)
    public List<AcademicResultsDto.AuditRow> auditLog(Long classId) {
        return auditRepository.findTop50ByClassIdAndSemesterOrderByAtDesc(classId, KEY).stream()
                .map(a -> new AcademicResultsDto.AuditRow(a.getId(), a.getAction(), a.getActor(), a.getDetails(), a.getAt())).toList();
    }

    @Transactional
    public ProgressionDto.StatusView calculate(Long classId, String actor) {
        SchoolClass c = schoolClass(classId);
        AnnualResultSet annual = requireAnnualApproved(classId);
        ProgressionSet set = sets.findByClassId(classId).orElseGet(() -> {
            ProgressionSet n = new ProgressionSet();
            n.setClassId(classId);
            return sets.save(n);
        });
        if (!"DRAFT".equals(set.getStatus()) && !"CALCULATED".equals(set.getStatus())) {
            throw new ConflictException("The progression is under deliberation, approved or published: reopen it first");
        }
        ProgressionRules r = rules();
        ProgressionLogic.Rules logic = new ProgressionLogic.Rules(r.isConditionalEnabled(), r.getMaxMissingCredits(), r.getMinAnnualAverage());

        // the decisions of the jury survive a recalculation
        Map<Long, Kept> kept = new HashMap<>();
        for (ProgressionDecision old : decisions.findBySetId(set.getId())) {
            if (old.getOverrideDecision() != null) {
                kept.put(old.getStudentId(), new Kept(old.getOverrideDecision(), old.getOverrideReason(), old.getOverriddenBy(), old.getOverriddenAt()));
            }
        }
        decisions.deleteBySetId(set.getId());
        decisions.flush();

        int count = 0;
        for (AnnualStudentResult row : annualRows.findBySetId(annual.getId())) {
            AcademicCalculator.AnnualResult y = MAPPER.readValue(row.getDetails(), AnnualService.Stored.class).annual();
            ProgressionLogic.Outcome o = ProgressionLogic.decide(y, logic);
            ProgressionDecision d = new ProgressionDecision();
            d.setSetId(set.getId());
            d.setStudentId(row.getStudentId());
            d.setAnnualAverage(row.getAnnualAverage());
            d.setAnnualStatus(row.getStatus());
            d.setCreditsObtained(row.getCreditsObtained());
            d.setCreditsTotal(row.getCreditsTotal());
            d.setMissingCredits(o.missingCredits());
            d.setProposed(o.decision());
            d.setExplanation(o.explanation().length() > 600 ? o.explanation().substring(0, 600) : o.explanation());
            Kept k = kept.get(row.getStudentId());
            if (k != null) {
                d.setOverrideDecision(k.decision());
                d.setOverrideReason(k.reason());
                d.setOverriddenBy(k.by());
                d.setOverriddenAt(k.at());
                d.setFinalDecision(k.decision());
            } else {
                d.setFinalDecision(o.decision());
            }
            decisions.save(d);
            count++;
        }
        set.setStatus("CALCULATED");
        set.setCalculatedAt(LocalDateTime.now());
        set.setCalculatedBy(actorName(actor));
        set.setNote(null);
        audit.record(classId, KEY, "PROGRESSION_CALCULATED", actorName(actor), count + " étudiants");
        return status(c, set, count);
    }

    /** The jury changes the decision of one student (with a reason), or goes back to the one proposed by the rules. */
    @Transactional
    public ProgressionDto.Row override(Long classId, Long studentId, ProgressionDto.OverrideRequest req, String actor) {
        ProgressionSet set = existing(classId);
        require(set, "CALCULATED");
        ProgressionDecision d = decisions.findBySetIdAndStudentId(set.getId(), studentId).orElseThrow(() -> new ResourceNotFoundException("Decision not found"));
        Student s = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        String v = req.decision().trim().toUpperCase(Locale.ROOT);
        String agent = actorName(actor);
        if (v.equals("PROPOSED")) {
            d.setOverrideDecision(null);
            d.setOverrideReason(null);
            d.setOverriddenBy(null);
            d.setOverriddenAt(null);
            d.setFinalDecision(d.getProposed());
            audit.record(classId, KEY, "PROGRESSION_OVERRIDE_CLEARED", agent, name(s));
        } else {
            if (!JURY.contains(v)) {
                throw new BadRequestException("The decision is PROMOTED, CONDITIONAL or REPEAT");
            }
            if (req.reason() == null || req.reason().isBlank()) {
                throw new BadRequestException("A reason is required to change a decision");
            }
            d.setOverrideDecision(v);
            d.setOverrideReason(req.reason().trim());
            d.setOverriddenBy(agent);
            d.setOverriddenAt(LocalDateTime.now());
            d.setFinalDecision(v);
            audit.record(classId, KEY, "PROGRESSION_OVERRIDE", agent, name(s) + " : " + d.getProposed() + " -> " + v + " (" + req.reason().trim() + ")");
        }
        return new ProgressionDto.Row(s.getId(), name(s), s.getStudentNumber(), d.getAnnualAverage(), d.getAnnualStatus(), d.getCreditsObtained(),
                d.getCreditsTotal(), d.getMissingCredits(), d.getProposed(), d.getOverrideDecision(), d.getFinalDecision(), d.getExplanation(),
                d.getOverrideReason(), d.getOverriddenBy());
    }

    @Transactional
    public ProgressionDto.StatusView submit(Long classId, String actor) {
        ProgressionSet set = existing(classId);
        require(set, "CALCULATED");
        requireAnnualApproved(classId);
        set.setStatus("PENDING_DELIBERATION");
        set.setSubmittedAt(LocalDateTime.now());
        audit.record(classId, KEY, "PROGRESSION_SUBMITTED", actorName(actor), "Soumis à la délibération");
        return status(schoolClass(classId), set, decisions.findBySetId(set.getId()).size());
    }

    @Transactional
    public ProgressionDto.StatusView approve(Long classId, String actor) {
        ProgressionSet set = existing(classId);
        require(set, "PENDING_DELIBERATION");
        requireAnnualApproved(classId);
        set.setStatus("APPROVED");
        set.setApprovedAt(LocalDateTime.now());
        set.setApprovedBy(actorName(actor));
        audit.record(classId, KEY, "PROGRESSION_APPROVED", actorName(actor), "Décisions de passage approuvées");
        return status(schoolClass(classId), set, decisions.findBySetId(set.getId()).size());
    }

    @Transactional
    public ProgressionDto.StatusView reject(Long classId, String actor, String reason) {
        ProgressionSet set = existing(classId);
        require(set, "PENDING_DELIBERATION");
        set.setStatus("CALCULATED");
        set.setNote(reason.trim());
        audit.record(classId, KEY, "PROGRESSION_REJECTED", actorName(actor), reason.trim());
        return status(schoolClass(classId), set, decisions.findBySetId(set.getId()).size());
    }

    @Transactional
    public ProgressionDto.StatusView publish(Long classId, String actor) {
        ProgressionSet set = existing(classId);
        require(set, "APPROVED");
        requireAnnualApproved(classId);
        set.setStatus("PUBLISHED");
        set.setPublishedAt(LocalDateTime.now());
        set.setPublishedBy(actorName(actor));
        audit.record(classId, KEY, "PROGRESSION_PUBLISHED", actorName(actor), "Décisions de passage publiées aux étudiants");
        notifications.notifyClassStudents(classId, NotificationType.NEW_GRADE, "Votre décision de passage en année supérieure est publiée : consultez « Passage en année supérieure ».");
        return status(schoolClass(classId), set, decisions.findBySetId(set.getId()).size());
    }

    @Transactional
    public ProgressionDto.StatusView reopen(Long classId, String actor, String reason) {
        ProgressionSet set = existing(classId);
        if (!"APPROVED".equals(set.getStatus()) && !"PUBLISHED".equals(set.getStatus())) {
            throw new ConflictException("Only approved or published results can be reopened");
        }
        String was = set.getStatus();
        set.setStatus("CALCULATED");
        set.setNote("Rouvert : " + reason.trim());
        set.setApprovedAt(null);
        set.setApprovedBy(null);
        set.setPublishedAt(null);
        set.setPublishedBy(null);
        audit.record(classId, KEY, "PROGRESSION_REOPENED", actorName(actor), "Depuis " + was + " : " + reason.trim());
        return status(schoolClass(classId), set, decisions.findBySetId(set.getId()).size());
    }

    // ====================================================== the student: published only

    @Transactional(readOnly = true)
    public List<ProgressionDto.StudentProgression> mine(String email) {
        User u = userRepository.findByEmail(email).filter(x -> x instanceof Student).orElseThrow(() -> new AccessDeniedException("Student account required"));
        List<ProgressionDto.StudentProgression> out = new ArrayList<>();
        for (ProgressionDecision d : decisions.findByStudentId(u.getId())) {
            ProgressionSet set = sets.findById(d.getSetId()).orElse(null);
            if (set == null || !"PUBLISHED".equals(set.getStatus())) {
                continue;
            }
            SchoolClass c = classRepository.findById(set.getClassId()).orElse(null);
            if (c == null) {
                continue;
            }
            out.add(new ProgressionDto.StudentProgression(c.getId(), c.getName(), c.getAcademicYear(), d.getFinalDecision(), d.getExplanation(),
                    d.getAnnualAverage(), d.getCreditsObtained(), d.getCreditsTotal(), d.getMissingCredits(), d.getOverrideDecision() != null));
        }
        out.sort(Comparator.comparing(ProgressionDto.StudentProgression::academicYear).reversed());
        return out;
    }

    // ====================================================== helpers

    private AnnualResultSet requireAnnualApproved(Long classId) {
        AnnualResultSet a = annualSets.findByClassId(classId).orElse(null);
        if (a == null || (!"APPROVED".equals(a.getStatus()) && !"PUBLISHED".equals(a.getStatus()))) {
            throw new ConflictException("The annual results must be approved first");
        }
        return a;
    }

    private ProgressionDto.StatusView status(SchoolClass c, ProgressionSet s, int students) {
        return new ProgressionDto.StatusView(c.getId(), c.getName(), c.getAcademicYear(), s == null ? "DRAFT" : s.getStatus(), s == null ? null : s.getCalculatedAt(),
                s == null ? null : s.getCalculatedBy(), s == null ? null : s.getSubmittedAt(), s == null ? null : s.getApprovedAt(), s == null ? null : s.getApprovedBy(),
                s == null ? null : s.getPublishedAt(), s == null ? null : s.getPublishedBy(), s == null ? null : s.getNote(), students);
    }

    private ProgressionSet existing(Long classId) {
        return sets.findByClassId(classId).orElseThrow(() -> new ResourceNotFoundException("No progression calculated yet"));
    }

    private static void require(ProgressionSet set, String expected) {
        if (!expected.equals(set.getStatus())) {
            throw new ConflictException("This action needs the progression to be " + expected + " (it is " + set.getStatus() + ")");
        }
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private String actorName(String email) {
        return userRepository.findByEmail(email).map(ProgressionService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}