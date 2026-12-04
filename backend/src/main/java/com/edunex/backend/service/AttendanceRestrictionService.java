package com.edunex.backend.service;

import com.edunex.backend.dto.AttendanceDto;
import com.edunex.backend.entity.AttendanceRestrictionRules;
import com.edunex.backend.entity.Elimination;
import com.edunex.backend.entity.ExamSession;
import com.edunex.backend.entity.RetakeEntry;
import com.edunex.backend.entity.RetakeExclusion;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.entity.User;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AttendanceRestrictionRulesRepository;
import com.edunex.backend.repository.EliminationRepository;
import com.edunex.backend.repository.ExamSessionRepository;
import com.edunex.backend.repository.RetakeEntryRepository;
import com.edunex.backend.repository.RetakeExclusionRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.SubjectRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Does an elimination for absences affect the retake? The institution chooses: not at all (default), only shown to the
 * administration, or the student gets no retake for that subject unless an agent allows him (with a reason).
 */
@Service
@RequiredArgsConstructor
public class AttendanceRestrictionService {

    private static final Set<String> MODES = Set.of("NONE", "FLAG", "EXCLUDE");

    private final AttendanceRestrictionRulesRepository rulesRepository;
    private final RetakeExclusionRepository exclusions;
    private final EliminationRepository eliminations;
    private final RetakeEntryRepository retakeEntries;
    private final ExamSessionRepository sessions;
    private final StudentRepository studentRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final AcademicAuditService audit;

    @Transactional
    public AttendanceRestrictionRules rules() {
        return rulesRepository.findAll().stream().findFirst().orElseGet(() -> rulesRepository.save(new AttendanceRestrictionRules()));
    }

    @Transactional
    public AttendanceDto.Rules rulesView() {
        return new AttendanceDto.Rules(rules().getMode());
    }

    @Transactional
    public AttendanceDto.Rules update(String mode, String actor) {
        String v = mode == null ? "" : mode.trim().toUpperCase(Locale.ROOT);
        if (!MODES.contains(v)) {
            throw new BadRequestException("The mode is NONE, FLAG or EXCLUDE");
        }
        AttendanceRestrictionRules r = rules();
        String before = r.getMode();
        r.setMode(v);
        audit.record(null, null, "ATTENDANCE_RULE_CHANGED", actorName(actor), before + " -> " + v);
        return new AttendanceDto.Rules(v);
    }

    /** Called while the retake list is generated: true when this student must not get a retake for this subject. */
    @Transactional
    public boolean blocks(Long sessionId, Long studentId, Long subjectId) {
        if (!"EXCLUDE".equals(rules().getMode())) {
            return false;
        }
        Elimination e = eliminations.findByStudentIdAndSubjectId(studentId, subjectId).orElse(null);
        if (e == null || e.getWaivedAt() != null) {
            return false;
        }
        RetakeExclusion x = exclusions.findBySessionIdAndStudentIdAndSubjectId(sessionId, studentId, subjectId).orElse(null);
        if (x != null && x.isOverridden()) {
            return false;
        }
        if (x == null) {
            x = new RetakeExclusion();
            x.setSessionId(sessionId);
            x.setStudentId(studentId);
            x.setSubjectId(subjectId);
            exclusions.save(x);
        }
        return true;
    }

    @Transactional(readOnly = true)
    public AttendanceDto.View view(Long sessionId) {
        sessions.findById(sessionId).orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        String mode = rulesRepository.findAll().stream().findFirst().map(AttendanceRestrictionRules::getMode).orElse("NONE");
        List<RetakeExclusion> excluded = "EXCLUDE".equals(mode) ? exclusions.findBySessionId(sessionId) : List.of();
        List<RetakeEntry> entries = retakeEntries.findBySessionId(sessionId);

        Set<Long> studentIds = new HashSet<>();
        Set<Long> subjectIds = new HashSet<>();
        excluded.forEach(x -> {
            studentIds.add(x.getStudentId());
            subjectIds.add(x.getSubjectId());
        });
        entries.forEach(en -> {
            studentIds.add(en.getStudentId());
            subjectIds.add(en.getSubjectId());
        });
        Map<Long, Student> students = studentRepository.findAllById(studentIds).stream().collect(Collectors.toMap(Student::getId, s -> s));
        Map<Long, Subject> subjects = subjectRepository.findAllById(subjectIds).stream().collect(Collectors.toMap(Subject::getId, s -> s));

        List<AttendanceDto.ExclusionRow> exclusionRows = new ArrayList<>();
        for (RetakeExclusion x : excluded) {
            Elimination e = eliminations.findByStudentIdAndSubjectId(x.getStudentId(), x.getSubjectId()).orElse(null);
            Student st = students.get(x.getStudentId());
            Subject sub = subjects.get(x.getSubjectId());
            if (e == null || e.getWaivedAt() != null || st == null || sub == null) {
                continue;
            }
            exclusionRows.add(new AttendanceDto.ExclusionRow(x.getId(), st.getId(), name(st), st.getStudentNumber(), sub.getId(), sub.getName(), e.getAbsences(),
                    e.getMaxAbsences(), x.isOverridden(), x.getOverrideReason(), x.getOverriddenBy()));
        }
        exclusionRows.sort(Comparator.comparing(AttendanceDto.ExclusionRow::studentName));

        List<AttendanceDto.FlagRow> flagged = new ArrayList<>();
        if (!"NONE".equals(mode)) {
            for (RetakeEntry en : entries) {
                Elimination e = eliminations.findByStudentIdAndSubjectId(en.getStudentId(), en.getSubjectId()).orElse(null);
                Student st = students.get(en.getStudentId());
                Subject sub = subjects.get(en.getSubjectId());
                if (e != null && e.getWaivedAt() == null && st != null && sub != null) {
                    flagged.add(new AttendanceDto.FlagRow(st.getId(), name(st), st.getStudentNumber(), sub.getId(), sub.getName(), e.getAbsences(), e.getMaxAbsences()));
                }
            }
            flagged.sort(Comparator.comparing(AttendanceDto.FlagRow::studentName));
        }
        return new AttendanceDto.View(mode, exclusionRows, flagged);
    }

    /** The agent allows a student to take the retake anyway: the reason is recorded. The list is then regenerated by the caller. */
    @Transactional
    public RetakeExclusion markOverridden(Long exclusionId, String reason, String actor) {
        RetakeExclusion x = exclusions.findById(exclusionId).orElseThrow(() -> new ResourceNotFoundException("Exclusion not found"));
        ExamSession s = sessions.findById(x.getSessionId()).orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        x.setOverridden(true);
        x.setOverrideReason(reason.trim());
        x.setOverriddenBy(actorName(actor));
        x.setOverriddenAt(LocalDateTime.now());
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_ATTENDANCE_OVERRIDE", actorName(actor),
                subjectName(x.getSubjectId()) + " : " + reason.trim());
        return x;
    }

    private String subjectName(Long id) {
        return subjectRepository.findById(id).map(Subject::getName).orElse("?");
    }

    private String actorName(String email) {
        return userRepository.findByEmail(email).map(AttendanceRestrictionService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}