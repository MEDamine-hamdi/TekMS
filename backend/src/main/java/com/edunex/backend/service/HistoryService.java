package com.edunex.backend.service;

import com.edunex.backend.dto.HistoryDto;
import com.edunex.backend.entity.AnnualResultSet;
import com.edunex.backend.entity.AnnualStudentResult;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.ExamSession;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.SessionResult;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AnnualResultSetRepository;
import com.edunex.backend.repository.AnnualStudentResultRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.ExamSessionRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.SessionResultRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The academic history of a student across years: semesters, retakes and annual results. Students only see what is published. */
@Service
@RequiredArgsConstructor
public class HistoryService {

    private final StudentResultRepository studentResults;
    private final ClassResultRepository classResults;
    private final ExamSessionRepository sessions;
    private final SessionResultRepository sessionResults;
    private final AnnualResultSetRepository annualSets;
    private final AnnualStudentResultRepository annualRows;
    private final SchoolClassRepository classRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public HistoryDto.View forStudent(String email) {
        Student st = userRepository.findByEmail(email).filter(u -> u instanceof Student).map(u -> (Student) u)
                .orElseThrow(() -> new AccessDeniedException("Student account required"));
        return new HistoryDto.View(name(st), st.getStudentNumber(), build(st.getId(), true));
    }

    @Transactional(readOnly = true)
    public HistoryDto.View forAdmin(Long studentId) {
        Student st = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        return new HistoryDto.View(name(st), st.getStudentNumber(), build(st.getId(), false));
    }

    @Transactional(readOnly = true)
    public List<HistoryDto.StudentHit> searchStudents(String q) {
        String needle = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        return studentRepository.findAll().stream()
                .filter(s -> needle.isEmpty() || (s.getFirstName() + " " + s.getLastName() + " " + s.getStudentNumber()).toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(Student::getLastName).thenComparing(Student::getFirstName))
                .limit(20).map(s -> new HistoryDto.StudentHit(s.getId(), name(s), s.getStudentNumber())).toList();
    }

    // ---------------------------------------------------------------

    private List<HistoryDto.Year> build(Long studentId, boolean publishedOnly) {
        Map<Long, HistoryDto.SemesterEntry[]> semesters = new HashMap<>();
        Map<Long, HistoryDto.AnnualEntry> annuals = new HashMap<>();
        Set<Long> classIds = new LinkedHashSet<>();

        for (StudentResult sr : studentResults.findByStudentId(studentId)) {
            ClassResult cr = classResults.findById(sr.getClassResultId()).orElse(null);
            if (cr == null || "DRAFT".equals(cr.getStatus()) || (publishedOnly && !"PUBLISHED".equals(cr.getStatus()))) {
                continue;
            }
            Double retakeAverage = null;
            String retakeStatus = null;
            for (ExamSession s : sessions.findByClassIdAndSemesterOrderByStartDateDesc(cr.getClassId(), cr.getSemester())) {
                if (!"RETAKE".equals(s.getType())) {
                    continue;
                }
                String st = s.getStatus();
                boolean visible = publishedOnly ? "PUBLISHED".equals(st)
                        : ("COMPLETED".equals(st) || "PENDING_DELIBERATION".equals(st) || "APPROVED".equals(st) || "PUBLISHED".equals(st));
                if (!visible) {
                    continue;
                }
                SessionResult r = sessionResults.findBySessionIdAndStudentId(s.getId(), studentId).orElse(null);
                if (r != null) {
                    retakeAverage = r.getSemesterAverage();
                    retakeStatus = r.getStatus();
                    break;
                }
            }
            HistoryDto.SemesterEntry entry = new HistoryDto.SemesterEntry(cr.getStatus(), sr.getSemesterAverage(), sr.getStatus(), sr.getCreditsObtained(),
                    sr.getCreditsTotal(), retakeAverage, retakeStatus);
            HistoryDto.SemesterEntry[] pair = semesters.computeIfAbsent(cr.getClassId(), k -> new HistoryDto.SemesterEntry[2]);
            pair["S2".equals(cr.getSemester()) ? 1 : 0] = entry;
            classIds.add(cr.getClassId());
        }

        for (AnnualStudentResult ar : annualRows.findByStudentId(studentId)) {
            AnnualResultSet set = annualSets.findById(ar.getSetId()).orElse(null);
            if (set == null || "DRAFT".equals(set.getStatus()) || (publishedOnly && !"PUBLISHED".equals(set.getStatus()))) {
                continue;
            }
            annuals.put(set.getClassId(), new HistoryDto.AnnualEntry(set.getStatus(), ar.getAnnualAverage(), ar.getStatus(), ar.getCreditsObtained(), ar.getCreditsTotal()));
            classIds.add(set.getClassId());
        }

        List<HistoryDto.Year> out = new ArrayList<>();
        for (Long classId : classIds) {
            SchoolClass c = classRepository.findById(classId).orElse(null);
            if (c == null) {
                continue;
            }
            HistoryDto.SemesterEntry[] pair = semesters.get(classId);
            out.add(new HistoryDto.Year(c.getId(), c.getName(), c.getLevel(), c.getAcademicYear(), pair == null ? null : pair[0], pair == null ? null : pair[1],
                    annuals.get(classId)));
        }
        out.sort(Comparator.comparing(HistoryDto.Year::academicYear).reversed().thenComparing(HistoryDto.Year::className));
        return out;
    }

    private static String name(Student s) {
        return s.getFirstName() + " " + s.getLastName();
    }
}