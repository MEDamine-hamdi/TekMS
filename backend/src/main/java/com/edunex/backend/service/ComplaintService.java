package com.edunex.backend.service;

import com.edunex.backend.dto.ComplaintDto;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.ComplaintEvent;
import com.edunex.backend.entity.ComplaintRules;
import com.edunex.backend.entity.GradeComplaint;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.enums.UserStatus;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AdministrationAgentRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.ComplaintEventRepository;
import com.edunex.backend.repository.ComplaintRulesRepository;
import com.edunex.backend.repository.GradeComplaintRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.SubjectRepository;
import com.edunex.backend.repository.UserRepository;
import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Grade complaints: a student contests a published result, an administrative agent reviews and resolves it. */
@Service
@RequiredArgsConstructor
public class ComplaintService {

    private static final JsonMapper MAPPER = JsonMapper.builder().build();

    private final ComplaintRulesRepository rulesRepository;
    private final GradeComplaintRepository complaints;
    private final ComplaintEventRepository events;
    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final StudentRepository studentRepository;
    private final SchoolClassRepository classRepository;
    private final SubjectRepository subjectRepository;
    private final UserRepository userRepository;
    private final AdministrationAgentRepository agentRepository;
    private final AcademicAuditService audit;
    private final NotificationService notifications;

    // ====================================================== rules

    @Transactional
    public ComplaintRules rules() {
        return rulesRepository.findAll().stream().findFirst().orElseGet(() -> rulesRepository.save(new ComplaintRules()));
    }

    @Transactional
    public ComplaintDto.Rules rulesView() {
        ComplaintRules r = rules();
        return new ComplaintDto.Rules(r.getWindowDays(), r.getMaxOpen());
    }

    @Transactional
    public ComplaintDto.Rules updateRules(ComplaintDto.Rules req) {
        ComplaintRules r = rules();
        r.setWindowDays(req.windowDays());
        r.setMaxOpen(req.maxOpen());
        return new ComplaintDto.Rules(r.getWindowDays(), r.getMaxOpen());
    }

    // ====================================================== the student

    /** The published results the student can contest, with the subjects and whether the period is still open. */
    @Transactional
    public List<ComplaintDto.Target> targets(String email) {
        Student st = student(email);
        ComplaintRules rules = rules();
        List<ComplaintDto.Target> out = new ArrayList<>();
        for (StudentResult sr : studentResults.findByStudentId(st.getId())) {
            ClassResult cr = classResults.findById(sr.getClassResultId()).orElse(null);
            if (cr == null || !"PUBLISHED".equals(cr.getStatus())) {
                continue;
            }
            SchoolClass c = classRepository.findById(cr.getClassId()).orElse(null);
            if (c == null) {
                continue;
            }
            List<ComplaintDto.SubjectOpt> subjects = new ArrayList<>();
            for (BasketResult b : parse(sr.getDetails()).baskets()) {
                for (SubjectResult s : b.subjects()) {
                    subjects.add(new ComplaintDto.SubjectOpt(s.subjectId(), s.name()));
                }
            }
            subjects.sort(Comparator.comparing(ComplaintDto.SubjectOpt::name));
            boolean open = ComplaintFlow.windowOpen(cr.getPublishedAt(), rules.getWindowDays(), LocalDateTime.now());
            out.add(new ComplaintDto.Target(c.getId(), c.getName(), c.getAcademicYear(), cr.getSemester(), cr.getPublishedAt(), open,
                    open ? null : "Le délai de réclamation pour ces résultats est dépassé.", subjects));
        }
        out.sort(Comparator.comparing(ComplaintDto.Target::academicYear).reversed().thenComparing(ComplaintDto.Target::semester));
        return out;
    }

    @Transactional
    public ComplaintDto.Detail submit(String email, ComplaintDto.Submit req) {
        Student st = student(email);
        ComplaintRules rules = rules();
        String sem = semester(req.semester());
        ClassResult cr = classResults.findByClassIdAndSemester(req.classId(), sem)
                .orElseThrow(() -> new BadRequestException("These results are not published"));
        if (!"PUBLISHED".equals(cr.getStatus())) {
            throw new BadRequestException("These results are not published");
        }
        StudentResult sr = studentResults.findByClassResultIdAndStudentId(cr.getId(), st.getId())
                .orElseThrow(() -> new AccessDeniedException("These results are not yours"));
        if (!ComplaintFlow.windowOpen(cr.getPublishedAt(), rules.getWindowDays(), LocalDateTime.now())) {
            throw new ConflictException("The complaint period for these results is over");
        }
        SemesterResult result = parse(sr.getDetails());
        Double snapshot = result.average();
        if (req.subjectId() != null) {
            SubjectResult found = null;
            for (BasketResult b : result.baskets()) {
                for (SubjectResult s : b.subjects()) {
                    if (s.subjectId() == req.subjectId()) {
                        found = s;
                    }
                }
            }
            if (found == null) {
                throw new BadRequestException("This subject is not part of your result");
            }
            snapshot = found.average() != null ? found.average() : found.provisional();
        }
        List<GradeComplaint> mine = complaints.findByStudentIdOrderByCreatedAtDesc(st.getId());
        long inProgress = mine.stream().filter(c -> ComplaintFlow.isActive(c.getStatus())).count();
        if (inProgress >= rules.getMaxOpen()) {
            throw new ConflictException("You already have " + inProgress + " complaints in progress");
        }
        boolean duplicate = mine.stream().anyMatch(c -> ComplaintFlow.isActive(c.getStatus()) && c.getClassId().equals(req.classId())
                && c.getSemester().equals(sem) && Objects.equals(c.getSubjectId(), req.subjectId()));
        if (duplicate) {
            throw new ConflictException("A complaint about this result is already in progress");
        }
        GradeComplaint c = new GradeComplaint();
        c.setStudentId(st.getId());
        c.setClassId(req.classId());
        c.setSemester(sem);
        c.setSubjectId(req.subjectId());
        c.setMessage(req.message().trim());
        c.setSnapshotAverage(snapshot);
        c = complaints.save(c);
        event(c, "SUBMITTED", name(st), "STUDENT", c.getMessage());
        audit.record(c.getClassId(), sem, "COMPLAINT_SUBMITTED", name(st), "Réclamation de " + name(st) + (req.subjectId() != null ? " (une matière)" : " (résultat du semestre)"));
        notifyAgents(name(st) + " a déposé une réclamation de note : à examiner.");
        return detailOf(c);
    }

    @Transactional(readOnly = true)
    public List<ComplaintDto.Row> mine(String email) {
        Student st = student(email);
        return rows(complaints.findByStudentIdOrderByCreatedAtDesc(st.getId()));
    }

    @Transactional(readOnly = true)
    public ComplaintDto.Detail myDetail(String email, Long id) {
        return detailOf(own(email, id));
    }

    @Transactional
    public ComplaintDto.Detail studentComment(String email, Long id, String message) {
        GradeComplaint c = own(email, id);
        require(c, "comment");
        event(c, "COMMENT", name(student(email)), "STUDENT", message.trim());
        notifyAgents(name(student(email)) + " a ajouté un message à sa réclamation de note.");
        return detailOf(c);
    }

    @Transactional
    public ComplaintDto.Detail withdraw(String email, Long id) {
        GradeComplaint c = own(email, id);
        c.setStatus(require(c, "withdraw"));
        event(c, "WITHDRAWN", name(student(email)), "STUDENT", null);
        return detailOf(c);
    }

    // ====================================================== the administration

    @Transactional(readOnly = true)
    public List<ComplaintDto.Row> list(String status) {
        List<GradeComplaint> all = complaints.findTop300ByOrderByCreatedAtDesc();
        String s = status == null ? "ACTIVE" : status.trim().toUpperCase(Locale.ROOT);
        if (s.equals("ACTIVE")) {
            all = all.stream().filter(c -> ComplaintFlow.isActive(c.getStatus())).toList();
        } else if (!s.equals("ALL")) {
            all = all.stream().filter(c -> c.getStatus().equals(s)).toList();
        }
        return rows(all);
    }

    @Transactional(readOnly = true)
    public ComplaintDto.Detail detail(Long id) {
        return detailOf(complaint(id));
    }

    @Transactional
    public ComplaintDto.Detail take(Long id, String actor) {
        GradeComplaint c = complaint(id);
        c.setStatus(require(c, "take"));
        event(c, "TAKEN", actorName(actor), "AGENT", null);
        tellStudent(c, "Votre réclamation de note est en cours d'examen.");
        return detailOf(c);
    }

    @Transactional
    public ComplaintDto.Detail agentComment(Long id, String actor, String message) {
        GradeComplaint c = complaint(id);
        require(c, "comment");
        event(c, "COMMENT", actorName(actor), "AGENT", message.trim());
        tellStudent(c, "L'administration a répondu à votre réclamation de note.");
        return detailOf(c);
    }

    @Transactional
    public ComplaintDto.Detail accept(Long id, String actor, String resolution) {
        return resolve(id, actor, "accept", "ACCEPTED", resolution, "Votre réclamation de note a été acceptée : ");
    }

    @Transactional
    public ComplaintDto.Detail reject(Long id, String actor, String reason) {
        return resolve(id, actor, "reject", "REJECTED", reason, "Votre réclamation de note a été refusée : ");
    }

    // ====================================================== helpers

    private ComplaintDto.Detail resolve(Long id, String actor, String action, String eventAction, String text, String prefix) {
        GradeComplaint c = complaint(id);
        c.setStatus(require(c, action));
        c.setResolvedAt(LocalDateTime.now());
        c.setResolvedBy(actorName(actor));
        c.setResolution(text.trim());
        event(c, eventAction, actorName(actor), "AGENT", text.trim());
        audit.record(c.getClassId(), c.getSemester(), "COMPLAINT_" + eventAction, actorName(actor), text.trim());
        tellStudent(c, prefix + text.trim());
        return detailOf(c);
    }

    /** The new status for the action, or a clear error when the complaint is already closed. */
    private static String require(GradeComplaint c, String action) {
        String next = ComplaintFlow.next(c.getStatus(), action);
        if (next == null) {
            throw new ConflictException("This complaint cannot be changed this way (it is " + c.getStatus() + ")");
        }
        return next;
    }

    private void event(GradeComplaint c, String action, String actor, String role, String message) {
        ComplaintEvent e = new ComplaintEvent();
        e.setComplaintId(c.getId());
        e.setAction(action);
        e.setActor(actor);
        e.setActorRole(role);
        e.setMessage(message == null || message.isBlank() ? null : (message.length() > 1500 ? message.substring(0, 1500) : message));
        events.save(e);
    }

    private ComplaintDto.Detail detailOf(GradeComplaint c) {
        List<ComplaintDto.EventRow> list = events.findByComplaintIdOrderByAtAsc(c.getId()).stream()
                .map(e -> new ComplaintDto.EventRow(e.getId(), e.getAction(), e.getActor(), e.getActorRole(), e.getMessage(), e.getAt())).toList();
        List<ComplaintDto.Row> row = rows(List.of(c));
        if (row.isEmpty()) {
            throw new ResourceNotFoundException("Complaint not found");
        }
        return new ComplaintDto.Detail(row.get(0), list);
    }

    private List<ComplaintDto.Row> rows(List<GradeComplaint> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(GradeComplaint::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, s -> s));
        Map<Long, SchoolClass> classes = classRepository.findAllById(list.stream().map(GradeComplaint::getClassId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(SchoolClass::getId, s -> s));
        Set<Long> subjectIds = list.stream().map(GradeComplaint::getSubjectId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Subject> subjects = subjectRepository.findAllById(subjectIds).stream().collect(Collectors.toMap(Subject::getId, s -> s));
        List<ComplaintDto.Row> out = new ArrayList<>();
        for (GradeComplaint c : list) {
            Student st = students.get(c.getStudentId());
            SchoolClass cl = classes.get(c.getClassId());
            if (st == null || cl == null) {
                continue;
            }
            Subject sub = c.getSubjectId() == null ? null : subjects.get(c.getSubjectId());
            out.add(new ComplaintDto.Row(c.getId(), st.getId(), name(st), st.getStudentNumber(), cl.getId(), cl.getName(), cl.getAcademicYear(), c.getSemester(),
                    c.getSubjectId(), sub == null ? null : sub.getName(), c.getMessage(), c.getStatus(), c.getSnapshotAverage(), c.getCreatedAt(),
                    c.getResolvedAt(), c.getResolvedBy(), c.getResolution()));
        }
        return out;
    }

    private void notifyAgents(String message) {
        List<User> agents = new ArrayList<>();
        agentRepository.findAll().stream().filter(a -> a.getStatus() == UserStatus.ACTIVE).forEach(agents::add);
        if (!agents.isEmpty()) {
            notifications.notifyUsers(agents, NotificationType.NEW_GRADE, message);
        }
    }

    private void tellStudent(GradeComplaint c, String message) {
        studentRepository.findById(c.getStudentId()).ifPresent(st -> {
            List<User> who = new ArrayList<>();
            who.add(st);
            notifications.notifyUsers(who, NotificationType.NEW_GRADE, message);
        });
    }

    private static SemesterResult parse(String json) {
        return MAPPER.readValue(json, SemesterResult.class);
    }

    private static String semester(String s) {
        String v = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
        if (!v.equals("S1") && !v.equals("S2")) {
            throw new BadRequestException("The semester is S1 or S2");
        }
        return v;
    }

    private String actorName(String email) {
        return userRepository.findByEmail(email).map(ComplaintService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    private Student student(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Student).map(u -> (Student) u)
                .orElseThrow(() -> new AccessDeniedException("Student account required"));
    }

    private GradeComplaint own(String email, Long id) {
        Student st = student(email);
        GradeComplaint c = complaint(id);
        if (!c.getStudentId().equals(st.getId())) {
            throw new AccessDeniedException("This is not your complaint");
        }
        return c;
    }

    private GradeComplaint complaint(Long id) {
        return complaints.findById(id).orElseThrow(() -> new ResourceNotFoundException("Complaint not found"));
    }
}