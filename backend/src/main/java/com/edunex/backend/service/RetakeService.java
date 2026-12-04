package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicDto;
import com.edunex.backend.dto.RetakeDto;
import com.edunex.backend.entity.AcademicRules;
import com.edunex.backend.entity.Basket;
import com.edunex.backend.entity.BasketSubject;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.ExamSession;
import com.edunex.backend.entity.Grade;
import com.edunex.backend.entity.Professor;
import com.edunex.backend.entity.RetakeEntry;
import com.edunex.backend.entity.RetakeGradeHistory;
import com.edunex.backend.entity.RetakeRules;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.SessionResult;
import com.edunex.backend.entity.SessionSlot;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.EvaluationType;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.enums.UserStatus;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AdministrationAgentRepository;
import com.edunex.backend.repository.BasketRepository;
import com.edunex.backend.repository.BasketSubjectRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.ExamSessionRepository;
import com.edunex.backend.repository.GradeRepository;
import com.edunex.backend.repository.ProfessorRepository;
import com.edunex.backend.repository.RetakeEntryRepository;
import com.edunex.backend.repository.RetakeGradeHistoryRepository;
import com.edunex.backend.repository.RetakeRulesRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.SessionResultRepository;
import com.edunex.backend.repository.SessionSlotRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.SubjectRepository;
import com.edunex.backend.repository.UserRepository;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Retake sessions: eligibility, schedule, grade entry and validation, results. The original grades are never touched. */
@Service
@RequiredArgsConstructor
public class RetakeService {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<String> POLICIES = Set.of("REPLACE", "KEEP_HIGHEST");
    private static final Set<String> ELIGIBILITY = Set.of("BELOW_THRESHOLD_IN_FAILED_BASKETS", "ALL_SUBJECTS_OF_FAILED_BASKETS", "BELOW_THRESHOLD_IF_SEMESTER_FAILED");

    private final RetakeRulesRepository rulesRepository;
    private final ExamSessionRepository sessions;
    private final SessionSlotRepository slots;
    private final RetakeEntryRepository entries;
    private final RetakeGradeHistoryRepository history;
    private final SessionResultRepository sessionResults;
    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final BasketRepository baskets;
    private final BasketSubjectRepository basketSubjects;
    private final SchoolClassRepository classRepository;
    private final SubjectRepository subjectRepository;
    private final StudentRepository studentRepository;
    private final ProfessorRepository professorRepository;
    private final AdministrationAgentRepository agentRepository;
    private final GradeRepository gradeRepository;
    private final UserRepository userRepository;
    private final AcademicRulesService academicRules;
    private final AcademicResultsService academicResults;
    private final AcademicAuditService audit;
    private final NotificationService notifications;
    private final AttendanceRestrictionService attendanceRestriction;

    // ====================================================== rules

    @Transactional
    public RetakeRules rules() {
        return rulesRepository.findAll().stream().findFirst().orElseGet(() -> rulesRepository.save(new RetakeRules()));
    }

    @Transactional
    public RetakeDto.Rules rulesView() {
        return toDto(rules());
    }

    @Transactional
    public RetakeDto.Rules updateRules(RetakeDto.Rules r) {
        AcademicRules academic = academicRules.get();
        if (!POLICIES.contains(r.gradePolicy()) || !ELIGIBILITY.contains(r.eligibility())) {
            throw new BadRequestException("Unknown retake rule");
        }
        if (Arrays.stream(EvaluationType.values()).noneMatch(x -> x.name().equals(r.component()))) {
            throw new BadRequestException("Unknown evaluation type");
        }
        if (r.capGrade() != null && (r.capGrade() < 0 || r.capGrade() > academic.getGradingScale())) {
            throw new BadRequestException("The maximum grade must be between 0 and the grading scale");
        }
        if (r.maxSubjects() != null && (r.maxSubjects() < 1 || r.maxSubjects() > 50)) {
            throw new BadRequestException("The maximum number of subjects must be between 1 and 50");
        }
        RetakeRules e = rules();
        e.setGradePolicy(r.gradePolicy());
        e.setCapGrade(r.capGrade());
        e.setEligibility(r.eligibility());
        e.setComponent(r.component());
        e.setMaxSubjects(r.maxSubjects());
        return toDto(e);
    }

    private static RetakeDto.Rules toDto(RetakeRules e) {
        return new RetakeDto.Rules(e.getGradePolicy(), e.getCapGrade(), e.getEligibility(), e.getComponent(), e.getMaxSubjects());
    }

    // ====================================================== sessions

    @Transactional(readOnly = true)
    public List<RetakeDto.SessionView> list(Long classId, String semester) {
        SchoolClass c = schoolClass(classId);
        return sessions.findByClassIdAndSemesterOrderByStartDateDesc(classId, semester(semester)).stream().map(s -> view(s, c)).toList();
    }

    @Transactional
    public RetakeDto.SessionView create(RetakeDto.SessionSave req, String actor) {
        SchoolClass c = schoolClass(req.classId());
        ExamSession s = new ExamSession();
        apply(s, req);
        s.setCreatedBy(actorName(actor));
        s = sessions.save(s);
        audit.record(c.getId(), s.getSemester(), "SESSION_CREATED", actorName(actor), s.getName() + " (" + s.getType() + ")");
        return view(s, c);
    }

    @Transactional
    public RetakeDto.SessionView update(Long id, RetakeDto.SessionSave req, String actor) {
        ExamSession s = session(id);
        requireStatus(s, "DRAFT");
        if (!s.getClassId().equals(req.classId())) {
            throw new BadRequestException("The class of a session cannot change");
        }
        apply(s, req);
        return view(s, schoolClass(s.getClassId()));
    }

    @Transactional
    public void delete(Long id, String actor) {
        ExamSession s = session(id);
        requireStatus(s, "DRAFT");
        entries.deleteAll(entries.findBySessionId(id));
        slots.deleteAll(slots.findBySessionId(id));
        sessions.delete(s);
        audit.record(s.getClassId(), s.getSemester(), "SESSION_DELETED", actorName(actor), s.getName());
    }

    @Transactional(readOnly = true)
    public RetakeDto.SessionDetail detail(Long id) {
        ExamSession s = session(id);
        SchoolClass c = schoolClass(s.getClassId());
        List<RetakeEntry> es = entries.findBySessionId(id);
        List<AcademicDto.SubjectOption> options = subjectOptions(s);
        Set<Long> optionIds = options.stream().map(AcademicDto.SubjectOption::id).collect(Collectors.toSet());
        Map<Long, List<RetakeDto.ProfOption>> professors = new HashMap<>();
        for (Professor p : professorRepository.findAll()) {
            if (p.getStatus() != UserStatus.ACTIVE) {
                continue;
            }
            for (Subject sub : subjectRepository.findByProfessorsId(p.getId())) {
                if (optionIds.contains(sub.getId())) {
                    professors.computeIfAbsent(sub.getId(), k -> new ArrayList<>()).add(new RetakeDto.ProfOption(p.getId(), name(p)));
                }
            }
        }
        return new RetakeDto.SessionDetail(view(s, c), slotViews(s, es), entryViews(es), options, professors);
    }

    /** Builds (or completes) the list of students who must retake, from the approved or published main results. */
    @Transactional
    public RetakeDto.SessionDetail generate(Long id, String actor) {
        ExamSession s = session(id);
        requireType(s, "RETAKE");
        requireStatus(s, "DRAFT", "SCHEDULED");
        ClassResult cr = classResults.findByClassIdAndSemester(s.getClassId(), s.getSemester())
                .orElseThrow(() -> new ConflictException("The results of the main session must be approved first"));
        if (!"APPROVED".equals(cr.getStatus()) && !"PUBLISHED".equals(cr.getStatus())) {
            throw new ConflictException("The results of the main session must be approved first");
        }
        RetakeRules rr = rules();
        Map<String, RetakeEntry> existing = new HashMap<>();
        for (RetakeEntry e : entries.findBySessionId(id)) {
            existing.put(e.getStudentId() + ":" + e.getSubjectId(), e);
        }
        Map<Long, List<Grade>> gradeCache = new HashMap<>();
        Set<String> keep = new HashSet<>();
        int added = 0;
        for (StudentResult sr : studentResults.findByClassResultId(cr.getId())) {
            for (RetakeLogic.Candidate c : RetakeLogic.eligible(parse(sr.getDetails()), rr.getEligibility(), rr.getMaxSubjects())) {
                if (attendanceRestriction.blocks(id, sr.getStudentId(), c.subjectId())) {
                    continue;
                }
                String key = sr.getStudentId() + ":" + c.subjectId();
                keep.add(key);
                if (existing.containsKey(key)) {
                    continue;
                }
                RetakeEntry e = new RetakeEntry();
                e.setSessionId(id);
                e.setStudentId(sr.getStudentId());
                e.setSubjectId(c.subjectId());
                e.setReason(c.reason().length() > 300 ? c.reason().substring(0, 300) : c.reason());
                e.setOriginalAverage(c.average());
                e.setOriginalGrade(originalComponent(gradeCache, sr.getStudentId(), c.subjectId(), rr.getComponent(), c.average()));
                entries.save(e);
                added++;
            }
        }
        int removed = 0;
        for (Map.Entry<String, RetakeEntry> x : existing.entrySet()) {
            RetakeEntry e = x.getValue();
            if (!keep.contains(x.getKey()) && "EMPTY".equals(e.getGradeStatus()) && "PENDING".equals(e.getParticipation())) {
                entries.delete(e);
                removed++;
            }
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_LIST_GENERATED", actorName(actor), added + " ajouté(s), " + removed + " retiré(s)");
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail setSlots(Long id, RetakeDto.SlotsSave req, String actor) {
        ExamSession s = session(id);
        requireType(s, "RETAKE");
        requireStatus(s, "DRAFT", "SCHEDULED");
        List<RetakeEntry> es = entries.findBySessionId(id);
        Map<Long, Set<Long>> studentsBySubject = new HashMap<>();
        for (RetakeEntry e : es) {
            studentsBySubject.computeIfAbsent(e.getSubjectId(), k -> new HashSet<>()).add(e.getStudentId());
        }
        List<RetakeDto.SlotInput> list = req.slots();
        Set<Long> seen = new HashSet<>();
        for (RetakeDto.SlotInput in : list) {
            if (!studentsBySubject.containsKey(in.subjectId())) {
                throw new BadRequestException("A subject has no student to retake");
            }
            if (!seen.add(in.subjectId())) {
                throw new BadRequestException("A subject appears twice in the schedule");
            }
            if (!in.endTime().isAfter(in.startTime())) {
                throw new BadRequestException("The end time must be after the start time");
            }
            if (in.date().isBefore(s.getStartDate()) || in.date().isAfter(s.getEndDate())) {
                throw new BadRequestException("A date is outside the session period");
            }
            if (in.professorId() != null && subjectRepository.findByProfessorsId(in.professorId()).stream().noneMatch(x -> x.getId().equals(in.subjectId()))) {
                throw new BadRequestException("The professor does not teach this subject");
            }
        }
        for (int i = 0; i < list.size(); i++) {
            for (int j = i + 1; j < list.size(); j++) {
                RetakeDto.SlotInput a = list.get(i);
                RetakeDto.SlotInput b2 = list.get(j);
                if (!a.date().equals(b2.date()) || !(a.startTime().isBefore(b2.endTime()) && b2.startTime().isBefore(a.endTime()))) {
                    continue;
                }
                if (sameRoom(a.room(), b2.room())) {
                    throw new ConflictException("Two exams use the same room at the same time");
                }
                if (a.professorId() != null && a.professorId().equals(b2.professorId())) {
                    throw new ConflictException("A professor has two exams at the same time");
                }
                Set<Long> common = new HashSet<>(studentsBySubject.get(a.subjectId()));
                common.retainAll(studentsBySubject.get(b2.subjectId()));
                if (!common.isEmpty()) {
                    throw new ConflictException("A student has two retake exams at the same time");
                }
            }
            RetakeDto.SlotInput in = list.get(i);
            for (SessionSlot other : slots.findByExamDate(in.date())) {
                if (!other.getSessionId().equals(id) && sameRoom(in.room(), other.getRoom())
                        && in.startTime().isBefore(other.getEndTime()) && other.getStartTime().isBefore(in.endTime())) {
                    throw new ConflictException("A room is already used by another session at this time");
                }
            }
        }
        slots.deleteAll(slots.findBySessionId(id));
        slots.flush();
        for (RetakeDto.SlotInput in : list) {
            SessionSlot slot = new SessionSlot();
            slot.setSessionId(id);
            slot.setSubjectId(in.subjectId());
            slot.setExamDate(in.date());
            slot.setStartTime(in.startTime());
            slot.setEndTime(in.endTime());
            slot.setRoom(in.room() == null || in.room().isBlank() ? null : in.room().trim());
            slot.setProfessorId(in.professorId());
            slots.save(slot);
        }
        if ("SCHEDULED".equals(s.getStatus())) {
            convoke(s, es, "Le calendrier du rattrapage « " + s.getName() + " » a changé : ");
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_SCHEDULE_SET", actorName(actor), list.size() + " examen(s) planifié(s)");
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail publish(Long id, String actor) {
        ExamSession s = session(id);
        requireType(s, "RETAKE");
        requireStatus(s, "DRAFT");
        List<RetakeEntry> es = entries.findBySessionId(id);
        if (es.isEmpty()) {
            throw new ConflictException("No student is eligible: generate the list first");
        }
        Set<Long> scheduled = slots.findBySessionId(id).stream().map(SessionSlot::getSubjectId).collect(Collectors.toSet());
        for (RetakeEntry e : es) {
            if (!scheduled.contains(e.getSubjectId())) {
                throw new ConflictException("Every subject needs a date and time before publishing");
            }
        }
        s.setStatus("SCHEDULED");
        s.setPublishedAt(LocalDateTime.now());
        convoke(s, es, "Vous êtes convoqué(e) au rattrapage « " + s.getName() + " » : ");
        Set<Long> told = new HashSet<>();
        for (SessionSlot slot : slots.findBySessionId(id)) {
            if (slot.getProfessorId() != null && told.add(slot.getProfessorId())) {
                professorRepository.findById(slot.getProfessorId()).ifPresent(p -> tell(p, NotificationType.TIMETABLE_CHANGE,
                        "Vous êtes désigné(e) pour un examen de rattrapage (« " + s.getName() + " ») : consultez « Rattrapages »."));
            }
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_SCHEDULE_PUBLISHED", actorName(actor), s.getName());
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail close(Long id, String actor) {
        ExamSession s = session(id);
        requireType(s, "RETAKE");
        requireStatus(s, "SCHEDULED");
        List<RetakeEntry> es = entries.findBySessionId(id);
        if (es.isEmpty()) {
            throw new ConflictException("No student is eligible");
        }
        LocalDate today = LocalDate.now();
        for (SessionSlot slot : slots.findBySessionId(id)) {
            if (slot.getExamDate().isAfter(today)) {
                throw new ConflictException("A retake exam has not taken place yet");
            }
        }
        long open = es.stream().filter(e -> "DRAFT".equals(e.getGradeStatus()) || "SUBMITTED".equals(e.getGradeStatus())).count();
        if (open > 0) {
            throw new ConflictException(open + " grade(s) are not validated yet");
        }
        RetakeRules rr = rules();
        String agent = actorName(actor);
        Map<Long, Map<Long, AcademicResultsService.Adjustment>> adjustments = new HashMap<>();
        for (RetakeEntry e : es) {
            if ("EMPTY".equals(e.getGradeStatus())) {
                if ("PENDING".equals(e.getParticipation())) {
                    e.setParticipation("ABSENT");
                    log(e, "AUTO_ABSENT", null, null, agent, "Aucune note saisie à la clôture");
                }
                e.setGradeStatus("VALIDATED");
            }
            if ("PRESENT".equals(e.getParticipation()) && e.getGrade() != null) {
                double original = e.getOriginalGrade() != null ? e.getOriginalGrade() : (e.getOriginalAverage() != null ? e.getOriginalAverage() : 0);
                double fin = RetakeLogic.effective(original, e.getGrade(), rr.getGradePolicy(), rr.getCapGrade());
                e.setFinalGrade(fin);
                adjustments.computeIfAbsent(e.getStudentId(), k -> new HashMap<>())
                        .put(e.getSubjectId(), new AcademicResultsService.Adjustment(rr.getComponent(), fin));
            } else {
                e.setFinalGrade(null);
            }
        }
        ClassResult cr = classResults.findByClassIdAndSemester(s.getClassId(), s.getSemester())
                .orElseThrow(() -> new ConflictException("The results of the main session are missing"));
        Map<Long, StudentResult> before = studentResults.findByClassResultId(cr.getId()).stream()
                .collect(Collectors.toMap(StudentResult::getStudentId, x -> x, (a, c) -> a));
        Map<Long, SemesterResult> after = academicResults.recalculateWithRetakes(s.getClassId(), s.getSemester(), adjustments);
        sessionResults.deleteBySessionId(id);
        sessionResults.flush();
        for (Long studentId : es.stream().map(RetakeEntry::getStudentId).collect(Collectors.toSet())) {
            SemesterResult res = after.get(studentId);
            StudentResult prev = before.get(studentId);
            if (res == null || prev == null) {
                continue;
            }
            SessionResult r = new SessionResult();
            r.setSessionId(id);
            r.setStudentId(studentId);
            r.setPreviousAverage(prev.getSemesterAverage());
            r.setPreviousStatus(prev.getStatus());
            r.setSemesterAverage(res.average());
            r.setStatus(res.status());
            r.setDetails(MAPPER.writeValueAsString(res));
            sessionResults.save(r);
        }
        s.setStatus("COMPLETED");
        s.setCompletedAt(LocalDateTime.now());
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_CLOSED", agent, "Résultats recalculés avec les notes de rattrapage");
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail publishResults(Long id, String actor) {
        ExamSession s = session(id);
        requireStatus(s, "APPROVED");
        s.setStatus("PUBLISHED");
        s.setResultsPublishedAt(LocalDateTime.now());
        Set<Long> told = new HashSet<>();
        for (RetakeEntry e : entries.findBySessionId(id)) {
            if (told.add(e.getStudentId())) {
                studentRepository.findById(e.getStudentId()).ifPresent(st -> tell(st, NotificationType.NEW_GRADE,
                        "Vos résultats après le rattrapage « " + s.getName() + " » sont publiés : consultez « Rattrapages »."));
            }
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_RESULTS_PUBLISHED", actorName(actor), s.getName());
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail reopen(Long id, String actor, String reason) {
        ExamSession s = session(id);
        requireStatus(s, "COMPLETED", "PENDING_DELIBERATION", "APPROVED", "PUBLISHED");
        AnnualGuard.assertNotLocked(s.getClassId());
        sessionResults.deleteBySessionId(id);
        for (RetakeEntry e : entries.findBySessionId(id)) {
            e.setFinalGrade(null);
        }
        s.setStatus("SCHEDULED");
        s.setCompletedAt(null);
        s.setResultsPublishedAt(null);
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_REOPENED", actorName(actor), reason.trim());
        return detail(id);
    }

    @Transactional(readOnly = true)
    public List<RetakeDto.ResultRow> results(Long id) {
        session(id);
        List<SessionResult> list = sessionResults.findBySessionId(id);
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(SessionResult::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, x -> x));
        List<RetakeDto.ResultRow> out = new ArrayList<>();
        for (SessionResult r : list) {
            Student st = students.get(r.getStudentId());
            if (st != null) {
                out.add(new RetakeDto.ResultRow(st.getId(), name(st), st.getStudentNumber(), r.getPreviousAverage(), r.getPreviousStatus(),
                        r.getSemesterAverage(), r.getStatus()));
            }
        }
        out.sort(Comparator.comparing(RetakeDto.ResultRow::name));
        return out;
    }

    @Transactional(readOnly = true)
    public RetakeDto.ResultDetail resultDetail(Long id, Long studentId) {
        ExamSession s = session(id);
        SessionResult r = sessionResults.findBySessionIdAndStudentId(id, studentId).orElseThrow(() -> new ResourceNotFoundException("Result not found"));
        Student st = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        ClassResult cr = classResults.findByClassIdAndSemester(s.getClassId(), s.getSemester()).orElseThrow(() -> new ResourceNotFoundException("Results not found"));
        StudentResult prev = studentResults.findByClassResultIdAndStudentId(cr.getId(), studentId).orElseThrow(() -> new ResourceNotFoundException("Results not found"));
        List<RetakeEntry> mine = entries.findBySessionId(id).stream().filter(e -> e.getStudentId().equals(studentId)).toList();
        return new RetakeDto.ResultDetail(name(st), st.getStudentNumber(), parse(prev.getDetails()), parse(r.getDetails()), entryViews(mine));
    }

    @Transactional(readOnly = true)
    public List<RetakeDto.HistoryRow> historyOf(Long id) {
        session(id);
        List<RetakeGradeHistory> list = history.findTop300BySessionIdOrderByAtDesc(id);
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(RetakeGradeHistory::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, x -> x));
        Map<Long, Subject> subjects = subjectRepository.findAllById(list.stream().map(RetakeGradeHistory::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, x -> x));
        return list.stream().map(h -> new RetakeDto.HistoryRow(h.getId(),
                students.containsKey(h.getStudentId()) ? name(students.get(h.getStudentId())) : "?",
                subjects.containsKey(h.getSubjectId()) ? subjects.get(h.getSubjectId()).getName() : "?",
                h.getAction(), h.getOldGrade(), h.getNewGrade(), h.getActor(), h.getReason(), h.getAt())).toList();
    }

    // ====================================================== agent: participation, validation, correction

    @Transactional
    public void setParticipation(Long entryId, String value, String actor) {
        RetakeEntry e = entry(entryId);
        requireStatus(session(e.getSessionId()), "SCHEDULED");
        String v = value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
        if (!v.equals("PENDING") && !v.equals("PRESENT") && !v.equals("ABSENT")) {
            throw new BadRequestException("Unknown participation");
        }
        if ("VALIDATED".equals(e.getGradeStatus()) || "SUBMITTED".equals(e.getGradeStatus())) {
            throw new ConflictException("This grade is already submitted: return it first");
        }
        Double old = e.getGrade();
        if (v.equals("ABSENT")) {
            e.setGrade(null);
            e.setGradeStatus("EMPTY");
            log(e, "ABSENT", old, null, actorName(actor), null);
        }
        e.setParticipation(v);
    }

    @Transactional
    public void validateSlot(Long slotId, String actor) {
        SessionSlot slot = slot(slotId);
        requireStatus(session(slot.getSessionId()), "SCHEDULED");
        List<RetakeEntry> es = entries.findBySessionIdAndSubjectId(slot.getSessionId(), slot.getSubjectId());
        if (es.stream().anyMatch(e -> !"SUBMITTED".equals(e.getGradeStatus()) && !"VALIDATED".equals(e.getGradeStatus()))) {
            throw new ConflictException("The professor has not submitted all the grades");
        }
        String agent = actorName(actor);
        for (RetakeEntry e : es) {
            if ("SUBMITTED".equals(e.getGradeStatus())) {
                e.setGradeStatus("VALIDATED");
                e.setValidatedBy(agent);
                e.setValidatedAt(LocalDateTime.now());
                log(e, "VALIDATED", e.getGrade(), e.getGrade(), agent, null);
            }
        }
        ExamSession s = session(slot.getSessionId());
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_GRADES_VALIDATED", agent, subjectName(slot.getSubjectId()));
    }

    @Transactional
    public void returnSlot(Long slotId, String actor, String reason) {
        SessionSlot slot = slot(slotId);
        ExamSession s = session(slot.getSessionId());
        requireStatus(s, "SCHEDULED");
        String agent = actorName(actor);
        int count = 0;
        for (RetakeEntry e : entries.findBySessionIdAndSubjectId(slot.getSessionId(), slot.getSubjectId())) {
            if ("SUBMITTED".equals(e.getGradeStatus())) {
                e.setGradeStatus(e.getGrade() == null ? "EMPTY" : "DRAFT");
                e.setReturnNote(reason.trim());
                log(e, "RETURNED", e.getGrade(), e.getGrade(), agent, reason);
                count++;
            }
        }
        if (count == 0) {
            throw new ConflictException("No submitted grade to return");
        }
        if (slot.getProfessorId() != null) {
            professorRepository.findById(slot.getProfessorId()).ifPresent(p -> tell(p, NotificationType.NEW_GRADE,
                    "Les notes de rattrapage de « " + subjectName(slot.getSubjectId()) + " » vous sont renvoyées : " + reason.trim()));
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_GRADES_RETURNED", agent, subjectName(slot.getSubjectId()) + " : " + reason.trim());
    }

    @Transactional
    public RetakeDto.EntryView correct(Long entryId, RetakeDto.CorrectRequest req, String actor) {
        RetakeEntry e = entry(entryId);
        ExamSession s = session(e.getSessionId());
        requireStatus(s, "SCHEDULED");
        double scale = academicRules.get().getGradingScale();
        if (req.grade() < 0 || req.grade() > scale) {
            throw new BadRequestException("The grade must be between 0 and " + scale);
        }
        String agent = actorName(actor);
        Double old = e.getGrade();
        e.setParticipation("PRESENT");
        e.setGrade(req.grade());
        e.setGradeStatus("VALIDATED");
        e.setValidatedBy(agent);
        e.setValidatedAt(LocalDateTime.now());
        log(e, "CORRECTED", old, req.grade(), agent, req.reason());
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_GRADE_CORRECTED", agent, subjectName(e.getSubjectId()) + " : " + old + " -> " + req.grade() + " (" + req.reason().trim() + ")");
        return entryViews(List.of(e)).get(0);
    }

    // ====================================================== professor

    @Transactional(readOnly = true)
    public List<RetakeDto.ProfSlot> professorSlots(String email) {
        Professor p = professor(email);
        List<RetakeDto.ProfSlot> out = new ArrayList<>();
        for (SessionSlot slot : slots.findByProfessorId(p.getId())) {
            ExamSession s = sessions.findById(slot.getSessionId()).orElse(null);
            if (s == null || "DRAFT".equals(s.getStatus())) {
                continue;
            }
            SchoolClass c = classRepository.findById(s.getClassId()).orElse(null);
            out.add(new RetakeDto.ProfSlot(slot.getId(), s.getId(), s.getName(), c == null ? "" : c.getName(), s.getSemester(), subjectName(slot.getSubjectId()),
                    slot.getExamDate(), slot.getStartTime(), slot.getEndTime(), slot.getRoom(), s.getStatus(),
                    "SCHEDULED".equals(s.getStatus()) && !LocalDate.now().isBefore(slot.getExamDate()),
                    entryViews(entries.findBySessionIdAndSubjectId(s.getId(), slot.getSubjectId()))));
        }
        out.sort(Comparator.comparing(RetakeDto.ProfSlot::date).reversed());
        return out;
    }

    @Transactional
    public RetakeDto.EntryView enter(String email, Long entryId, RetakeDto.GradeRequest req) {
        Professor p = professor(email);
        RetakeEntry e = entry(entryId);
        ExamSession s = session(e.getSessionId());
        requireStatus(s, "SCHEDULED");
        SessionSlot slot = slots.findBySessionId(s.getId()).stream().filter(x -> x.getSubjectId().equals(e.getSubjectId())).findFirst()
                .orElseThrow(() -> new ConflictException("This exam has no schedule yet"));
        if (slot.getProfessorId() == null || !slot.getProfessorId().equals(p.getId())) {
            throw new AccessDeniedException("This retake exam is not assigned to you");
        }
        if (LocalDate.now().isBefore(slot.getExamDate())) {
            throw new ConflictException("The exam has not taken place yet");
        }
        if ("SUBMITTED".equals(e.getGradeStatus()) || "VALIDATED".equals(e.getGradeStatus())) {
            throw new ConflictException("This grade is already submitted: ask the administration to return it");
        }
        String actor = name(p);
        Double old = e.getGrade();
        if (Boolean.TRUE.equals(req.absent())) {
            e.setParticipation("ABSENT");
            e.setGrade(null);
            e.setGradeStatus("EMPTY");
            log(e, "ABSENT", old, null, actor, null);
        } else {
            if (req.grade() == null) {
                throw new BadRequestException("A grade is required");
            }
            double scale = academicRules.get().getGradingScale();
            if (req.grade() < 0 || req.grade() > scale) {
                throw new BadRequestException("The grade must be between 0 and " + scale);
            }
            e.setParticipation("PRESENT");
            e.setGrade(req.grade());
            e.setGradeStatus("DRAFT");
            e.setReturnNote(null);
            e.setEnteredBy(actor);
            e.setEnteredAt(LocalDateTime.now());
            log(e, "ENTERED", old, req.grade(), actor, null);
        }
        return entryViews(List.of(e)).get(0);
    }

    @Transactional
    public void submit(String email, Long slotId) {
        Professor p = professor(email);
        SessionSlot slot = slot(slotId);
        ExamSession s = session(slot.getSessionId());
        requireStatus(s, "SCHEDULED");
        if (slot.getProfessorId() == null || !slot.getProfessorId().equals(p.getId())) {
            throw new AccessDeniedException("This retake exam is not assigned to you");
        }
        List<RetakeEntry> es = entries.findBySessionIdAndSubjectId(s.getId(), slot.getSubjectId());
        long missing = es.stream().filter(e -> !"SUBMITTED".equals(e.getGradeStatus()) && !"VALIDATED".equals(e.getGradeStatus())
                && e.getGrade() == null && !"ABSENT".equals(e.getParticipation())).count();
        if (missing > 0) {
            throw new ConflictException(missing + " student(s) have neither a grade nor an absence");
        }
        String actor = name(p);
        for (RetakeEntry e : es) {
            if ("DRAFT".equals(e.getGradeStatus()) || ("EMPTY".equals(e.getGradeStatus()) && "ABSENT".equals(e.getParticipation()))) {
                e.setGradeStatus("SUBMITTED");
                log(e, "SUBMITTED", e.getGrade(), e.getGrade(), actor, null);
            }
        }
        List<User> agents = new ArrayList<>();
        agentRepository.findAll().stream().filter(a -> a.getStatus() == UserStatus.ACTIVE).forEach(agents::add);
        if (!agents.isEmpty()) {
            notifications.notifyUsers(agents, NotificationType.NEW_GRADE, actor + " a soumis les notes de rattrapage de « " + subjectName(slot.getSubjectId()) + " » : à valider.");
        }
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_GRADES_SUBMITTED", actor, subjectName(slot.getSubjectId()));
    }

    // ====================================================== student

    @Transactional
    public RetakeDto.StudentRetakes mine(String email) {
        Student st = student(email);
        RetakeRules rr = rules();
        List<RetakeDto.EligibleGroup> eligible = new ArrayList<>();
        for (StudentResult sr : studentResults.findByStudentId(st.getId())) {
            ClassResult cr = classResults.findById(sr.getClassResultId()).orElse(null);
            if (cr == null || !"PUBLISHED".equals(cr.getStatus())) {
                continue;
            }
            List<RetakeLogic.Candidate> cs = RetakeLogic.eligible(parse(sr.getDetails()), rr.getEligibility(), rr.getMaxSubjects());
            SchoolClass c = classRepository.findById(cr.getClassId()).orElse(null);
            if (!cs.isEmpty() && c != null) {
                eligible.add(new RetakeDto.EligibleGroup(c.getName(), c.getAcademicYear(), cr.getSemester(),
                        cs.stream().map(x -> new RetakeDto.EligibleSubject(x.subjectName(), x.basketName(), x.average(), x.reason())).toList()));
            }
        }
        Map<Long, List<RetakeEntry>> bySession = entries.findByStudentId(st.getId()).stream().collect(Collectors.groupingBy(RetakeEntry::getSessionId));
        List<RetakeDto.StudentSession> out = new ArrayList<>();
        for (Map.Entry<Long, List<RetakeEntry>> x : bySession.entrySet()) {
            ExamSession s = sessions.findById(x.getKey()).orElse(null);
            if (s == null || "DRAFT".equals(s.getStatus())) {
                continue;
            }
            boolean published = "PUBLISHED".equals(s.getStatus());
            Map<Long, SessionSlot> slotBySubject = slots.findBySessionId(s.getId()).stream().collect(Collectors.toMap(SessionSlot::getSubjectId, v -> v, (a, b) -> a));
            Map<Long, Subject> subjects = subjectRepository.findAllById(x.getValue().stream().map(RetakeEntry::getSubjectId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(Subject::getId, v -> v));
            List<RetakeDto.StudentSlot> rows = new ArrayList<>();
            for (RetakeEntry e : x.getValue()) {
                SessionSlot slot = slotBySubject.get(e.getSubjectId());
                Subject sub = subjects.get(e.getSubjectId());
                rows.add(new RetakeDto.StudentSlot(sub == null ? "?" : sub.getName(), slot == null ? null : slot.getExamDate(), slot == null ? null : slot.getStartTime(),
                        slot == null ? null : slot.getEndTime(), slot == null ? null : slot.getRoom(), published ? e.getParticipation() : null,
                        e.getOriginalGrade(), published ? e.getGrade() : null, published ? e.getFinalGrade() : null));
            }
            rows.sort(Comparator.comparing(RetakeDto.StudentSlot::date, Comparator.nullsLast(Comparator.naturalOrder())));
            SessionResult r = published ? sessionResults.findBySessionIdAndStudentId(s.getId(), st.getId()).orElse(null) : null;
            SchoolClass c = classRepository.findById(s.getClassId()).orElse(null);
            out.add(new RetakeDto.StudentSession(s.getId(), s.getName(), s.getStatus(), c == null ? "" : c.getName(), s.getStartDate(), s.getEndDate(), rows,
                    r == null ? null : parse(r.getDetails()), r == null ? null : r.getPreviousAverage(), r == null ? null : r.getSemesterAverage()));
        }
        out.sort(Comparator.comparing(RetakeDto.StudentSession::startDate).reversed());
        return new RetakeDto.StudentRetakes(eligible, out);
    }

    // ====================================================== helpers

    @Transactional
    public RetakeDto.SessionDetail submitResults(Long id, String actor) {
        ExamSession s = session(id);
        requireStatus(s, "COMPLETED");
        s.setStatus("PENDING_DELIBERATION");
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_SUBMITTED", actorName(actor), s.getName());
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail approveResults(Long id, String actor) {
        ExamSession s = session(id);
        requireStatus(s, "PENDING_DELIBERATION");
        s.setStatus("APPROVED");
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_APPROVED", actorName(actor), s.getName());
        return detail(id);
    }

    @Transactional
    public RetakeDto.SessionDetail rejectResults(Long id, String actor, String reason) {
        ExamSession s = session(id);
        requireStatus(s, "PENDING_DELIBERATION");
        s.setStatus("COMPLETED");
        audit.record(s.getClassId(), s.getSemester(), "RETAKE_REJECTED", actorName(actor), s.getName() + " : " + reason.trim());
        return detail(id);
    }

    private Double originalComponent(Map<Long, List<Grade>> cache, Long studentId, Long subjectId, String component, Double fallback) {
        List<Grade> all = cache.computeIfAbsent(subjectId, gradeRepository::findBySubjectId);
        double sum = 0;
        int n = 0;
        for (Grade g : all) {
            if (g.getStudent().getId().equals(studentId) && g.getEvaluationType().name().equals(component)) {
                sum += g.getValue();
                n++;
            }
        }
        return n == 0 ? fallback : sum / n;
    }

    private void convoke(ExamSession s, List<RetakeEntry> es, String prefix) {
        Map<Long, SessionSlot> slotBySubject = slots.findBySessionId(s.getId()).stream().collect(Collectors.toMap(SessionSlot::getSubjectId, v -> v, (a, b) -> a));
        Map<Long, Subject> subjects = subjectRepository.findAllById(es.stream().map(RetakeEntry::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, v -> v));
        Map<Long, List<RetakeEntry>> byStudent = es.stream().collect(Collectors.groupingBy(RetakeEntry::getStudentId, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Long, List<RetakeEntry>> x : byStudent.entrySet()) {
            StringBuilder sb = new StringBuilder(prefix);
            for (RetakeEntry e : x.getValue()) {
                SessionSlot slot = slotBySubject.get(e.getSubjectId());
                Subject sub = subjects.get(e.getSubjectId());
                if (slot != null && sub != null) {
                    sb.append(sub.getName()).append(" le ").append(slot.getExamDate().format(DAY)).append(" à ").append(slot.getStartTime())
                            .append(slot.getRoom() != null ? " (salle " + slot.getRoom() + ")" : "").append(" ; ");
                }
            }
            studentRepository.findById(x.getKey()).ifPresent(st -> tell(st, NotificationType.TIMETABLE_CHANGE, sb.toString()));
        }
    }

    private void tell(User u, NotificationType type, String message) {
        List<User> who = new ArrayList<>();
        who.add(u);
        notifications.notifyUsers(who, type, message);
    }

    private void log(RetakeEntry e, String action, Double oldGrade, Double newGrade, String actor, String reason) {
        RetakeGradeHistory h = new RetakeGradeHistory();
        h.setEntryId(e.getId());
        h.setSessionId(e.getSessionId());
        h.setStudentId(e.getStudentId());
        h.setSubjectId(e.getSubjectId());
        h.setAction(action);
        h.setOldGrade(oldGrade);
        h.setNewGrade(newGrade);
        h.setActor(actor);
        h.setReason(reason == null || reason.isBlank() ? null : (reason.length() > 500 ? reason.substring(0, 500) : reason.trim()));
        history.save(h);
    }

    private RetakeDto.SessionView view(ExamSession s, SchoolClass c) {
        List<RetakeEntry> es = entries.findBySessionId(s.getId());
        int graded = (int) es.stream().filter(e -> !"EMPTY".equals(e.getGradeStatus()) || "ABSENT".equals(e.getParticipation())).count();
        int validated = (int) es.stream().filter(e -> "VALIDATED".equals(e.getGradeStatus())).count();
        return new RetakeDto.SessionView(s.getId(), s.getName(), s.getType(), c.getId(), c.getName(), c.getAcademicYear(), s.getSemester(), s.getStartDate(),
                s.getEndDate(), s.getStatus(), s.getNote(), es.size(), graded, validated, s.getPublishedAt(), s.getCompletedAt(), s.getResultsPublishedAt());
    }

    private List<RetakeDto.SlotView> slotViews(ExamSession s, List<RetakeEntry> es) {
        List<SessionSlot> list = slots.findBySessionId(s.getId());
        Map<Long, Subject> subjects = subjectRepository.findAllById(list.stream().map(SessionSlot::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, v -> v));
        Map<Long, Professor> profs = professorRepository.findAllById(list.stream().map(SessionSlot::getProfessorId).filter(x -> x != null).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Professor::getId, v -> v));
        List<RetakeDto.SlotView> out = new ArrayList<>();
        for (SessionSlot slot : list) {
            List<RetakeEntry> mine = es.stream().filter(e -> e.getSubjectId().equals(slot.getSubjectId())).toList();
            Subject sub = subjects.get(slot.getSubjectId());
            Professor p = slot.getProfessorId() == null ? null : profs.get(slot.getProfessorId());
            out.add(new RetakeDto.SlotView(slot.getId(), slot.getSubjectId(), sub == null ? "?" : sub.getName(), slot.getExamDate(), slot.getStartTime(),
                    slot.getEndTime(), slot.getRoom(), slot.getProfessorId(), p == null ? null : name(p), mine.size(),
                    (int) mine.stream().filter(e -> "SUBMITTED".equals(e.getGradeStatus())).count(),
                    (int) mine.stream().filter(e -> "VALIDATED".equals(e.getGradeStatus())).count()));
        }
        out.sort(Comparator.comparing(RetakeDto.SlotView::date).thenComparing(RetakeDto.SlotView::startTime));
        return out;
    }

    private List<RetakeDto.EntryView> entryViews(List<RetakeEntry> es) {
        if (es.isEmpty()) {
            return List.of();
        }
        Map<Long, Student> students = studentRepository.findAllById(es.stream().map(RetakeEntry::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, v -> v));
        Map<Long, Subject> subjects = subjectRepository.findAllById(es.stream().map(RetakeEntry::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, v -> v));
        List<RetakeDto.EntryView> out = new ArrayList<>();
        for (RetakeEntry e : es) {
            Student st = students.get(e.getStudentId());
            Subject sub = subjects.get(e.getSubjectId());
            if (st == null || sub == null) {
                continue;
            }
            out.add(new RetakeDto.EntryView(e.getId(), st.getId(), name(st), st.getStudentNumber(), sub.getId(), sub.getName(), e.getReason(), e.getOriginalGrade(),
                    e.getOriginalAverage(), e.getParticipation(), e.getGrade(), e.getGradeStatus(), e.getFinalGrade(), e.getReturnNote()));
        }
        out.sort(Comparator.comparing(RetakeDto.EntryView::studentName).thenComparing(RetakeDto.EntryView::subjectName));
        return out;
    }

    private List<AcademicDto.SubjectOption> subjectOptions(ExamSession s) {
        List<Basket> bks = baskets.findByClassIdAndSemester(s.getClassId(), s.getSemester());
        if (bks.isEmpty()) {
            return List.of();
        }
        Set<Long> ids = basketSubjects.findByBasketIdIn(bks.stream().map(Basket::getId).toList()).stream().map(BasketSubject::getSubjectId).collect(Collectors.toSet());
        return subjectRepository.findAllById(ids).stream().sorted(Comparator.comparing(Subject::getName))
                .map(x -> new AcademicDto.SubjectOption(x.getId(), x.getName(), x.getCode())).toList();
    }

    private void apply(ExamSession s, RetakeDto.SessionSave req) {
        String type = req.type() == null ? "" : req.type().trim().toUpperCase(Locale.ROOT);
        if (!type.equals("MAIN") && !type.equals("RETAKE")) {
            throw new BadRequestException("The session is MAIN or RETAKE");
        }
        if (req.endDate().isBefore(req.startDate())) {
            throw new BadRequestException("The end date is before the start date");
        }
        s.setName(req.name().trim());
        s.setType(type);
        s.setClassId(req.classId());
        s.setSemester(semester(req.semester()));
        s.setStartDate(req.startDate());
        s.setEndDate(req.endDate());
        s.setNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
    }

    private static boolean sameRoom(String a, String b) {
        return a != null && !a.isBlank() && b != null && a.trim().equalsIgnoreCase(b.trim());
    }

    private static SemesterResult parse(String json) {
        return MAPPER.readValue(json, SemesterResult.class);
    }

    private static void requireStatus(ExamSession s, String... allowed) {
        for (String a : allowed) {
            if (a.equals(s.getStatus())) {
                return;
            }
        }
        throw new ConflictException("This action is not possible while the session is " + s.getStatus());
    }

    private static void requireType(ExamSession s, String type) {
        if (!type.equals(s.getType())) {
            throw new BadRequestException("This action is for retake sessions");
        }
    }

    private static String semester(String s) {
        String v = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
        if (!v.equals("S1") && !v.equals("S2")) {
            throw new BadRequestException("The semester is S1 or S2");
        }
        return v;
    }

    private String subjectName(Long id) {
        return subjectRepository.findById(id).map(Subject::getName).orElse("?");
    }

    private String actorName(String email) {
        return userRepository.findByEmail(email).map(RetakeService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    private Student student(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Student).map(u -> (Student) u)
                .orElseThrow(() -> new AccessDeniedException("Student account required"));
    }

    private Professor professor(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Professor).map(u -> (Professor) u)
                .orElseThrow(() -> new AccessDeniedException("Professor account required"));
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private ExamSession session(Long id) {
        return sessions.findById(id).orElseThrow(() -> new ResourceNotFoundException("Session not found"));
    }

    private SessionSlot slot(Long id) {
        return slots.findById(id).orElseThrow(() -> new ResourceNotFoundException("Exam not found"));
    }

    private RetakeEntry entry(Long id) {
        return entries.findById(id).orElseThrow(() -> new ResourceNotFoundException("Retake entry not found"));
    }
}