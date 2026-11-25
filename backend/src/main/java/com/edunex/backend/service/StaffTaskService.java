package com.edunex.backend.service;

import com.edunex.backend.dto.TaskDto;
import com.edunex.backend.entity.Exam;
import com.edunex.backend.entity.ExamSupervision;
import com.edunex.backend.entity.Professor;
import com.edunex.backend.entity.ProfessorKind;
import com.edunex.backend.entity.StaffTask;
import com.edunex.backend.entity.TimetableSession;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.enums.UserStatus;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.ExamSupervisionRepository;
import com.edunex.backend.repository.ProfessorKindRepository;
import com.edunex.backend.repository.ProfessorRepository;
import com.edunex.backend.repository.SessionAbsenceRepository;
import com.edunex.backend.repository.StaffTaskRepository;
import com.edunex.backend.repository.TimetableSessionRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Tasks for permanent professors, only when they are free (no lesson, no exam supervision, no other task). */
@Service
@RequiredArgsConstructor
public class StaffTaskService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final StaffTaskRepository tasks;
    private final ProfessorRepository professors;
    private final ProfessorKindRepository kinds;
    private final TimetableSessionRepository sessions;
    private final SessionAbsenceRepository absences;
    private final ExamSupervisionRepository supervisions;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    // ---------- administration ----------

    @Transactional(readOnly = true)
    public List<TaskDto.ProfAvail> available(LocalDate date, LocalTime start, LocalTime end) {
        checkSlot(start, end);
        return professors.findAll().stream()
                .filter(p -> p.getStatus() == UserStatus.ACTIVE && permanent(p.getId()))
                .sorted(Comparator.comparing(Professor::getLastName).thenComparing(Professor::getFirstName))
                .map(p -> {
                    String reason = busy(p, date, start, end);
                    return new TaskDto.ProfAvail(p.getId(), name(p), p.getEmail(), reason == null, reason);
                }).toList();
    }

    @Transactional
    public List<TaskDto.TaskRow> create(TaskDto.CreateTask req, String agentEmail) {
        checkSlot(req.startTime(), req.endTime());
        if (req.date().isBefore(LocalDate.now())) {
            throw new BadRequestException("The date is in the past");
        }
        User agent = userRepository.findByEmail(agentEmail).orElseThrow(() -> new AccessDeniedException("Unknown user"));
        List<StaffTask> created = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(req.professorIds())) {
            Professor p = professors.findById(id).orElseThrow(() -> new ResourceNotFoundException("Professor not found"));
            if (p.getStatus() != UserStatus.ACTIVE) {
                throw new BadRequestException("The professor account is not active");
            }
            if (!permanent(id)) {
                throw new BadRequestException("Only permanent professors can be assigned tasks");
            }
            String reason = busy(p, req.date(), req.startTime(), req.endTime());
            if (reason != null) {
                throw new ConflictException(name(p) + " is not free: " + reason);
            }
            StaffTask t = new StaffTask();
            t.setTitle(req.title().trim());
            t.setDescription(req.description() == null || req.description().isBlank() ? null : req.description().trim());
            t.setTaskDate(req.date());
            t.setStartTime(req.startTime());
            t.setEndTime(req.endTime());
            t.setProfessorId(id);
            t.setCreatedById(agent.getId());
            t.setCreatedBy(name(agent));
            created.add(tasks.save(t));
            tell(p, "Nouvelle tâche : « " + t.getTitle() + " » le " + req.date().format(DAY) + slot(t) + ".");
        }
        return rows(created);
    }

    @Transactional(readOnly = true)
    public List<TaskDto.TaskRow> adminList(String status) {
        List<StaffTask> all = tasks.findAllByOrderByTaskDateDescStartTimeAsc();
        if (status != null && !status.isBlank()) {
            String s = status.trim().toUpperCase(Locale.ROOT);
            all = all.stream().filter(t -> t.getStatus().equals(s)).toList();
        }
        return rows(all);
    }

    @Transactional
    public TaskDto.TaskRow cancel(Long id, String reason) {
        StaffTask t = task(id);
        if ("DONE".equals(t.getStatus())) {
            throw new ConflictException("This task is already done");
        }
        t.setStatus("CANCELLED");
        t.setCancelReason(reason == null || reason.isBlank() ? null : reason.trim());
        professors.findById(t.getProfessorId()).ifPresent(p -> tell(p, "La tâche « " + t.getTitle() + " » du "
                + t.getTaskDate().format(DAY) + " a été annulée." + (t.getCancelReason() != null ? " Motif : " + t.getCancelReason() : "")));
        return rows(List.of(t)).get(0);
    }

    // ---------- the professor ----------

    @Transactional(readOnly = true)
    public List<TaskDto.TaskRow> mine(String email) {
        Professor p = professor(email);
        return rows(tasks.findByProfessorIdOrderByTaskDateAscStartTimeAsc(p.getId()));
    }

    @Transactional
    public TaskDto.TaskRow start(String email, Long id) {
        StaffTask t = own(email, id);
        if (!"ASSIGNED".equals(t.getStatus())) {
            throw new ConflictException("This task cannot be started");
        }
        t.setStatus("IN_PROGRESS");
        return rows(List.of(t)).get(0);
    }

    @Transactional
    public TaskDto.TaskRow complete(String email, Long id, String note) {
        StaffTask t = own(email, id);
        if (!"ASSIGNED".equals(t.getStatus()) && !"IN_PROGRESS".equals(t.getStatus())) {
            throw new ConflictException("This task cannot be completed");
        }
        t.setStatus("DONE");
        t.setDoneAt(LocalDateTime.now());
        t.setProfessorNote(note == null || note.isBlank() ? null : note.trim());
        Professor p = professor(email);
        if (t.getCreatedById() != null) {
            userRepository.findById(t.getCreatedById()).ifPresent(agent -> {
                List<User> who = new ArrayList<>();
                who.add(agent);
                notificationService.notifyUsers(who, NotificationType.TIMETABLE_CHANGE,
                        name(p) + " a terminé la tâche « " + t.getTitle() + " » du " + t.getTaskDate().format(DAY) + ".");
            });
        }
        return rows(List.of(t)).get(0);
    }

    // ---------- helpers ----------

    private boolean permanent(Long professorId) {
        return kinds.findById(professorId).map(ProfessorKind::getKind).orElse("PERMANENT").equals("PERMANENT");
    }

    /** Why the professor is not free on this slot, or null when free. */
    private String busy(Professor p, LocalDate date, LocalTime start, LocalTime end) {
        if (start == null) {
            return null;
        }
        for (TimetableSession t : sessions.findByProfessorId(p.getId())) {
            if (t.getDayOfWeek() == date.getDayOfWeek() && overlaps(t.getStartTime(), t.getEndTime(), start, end)) {
                if (absences.existsBySessionIdAndDate(t.getId(), date)) {
                    return "Absence déclarée ce jour";
                }
                return "Cours : " + t.getSubject().getName() + " " + t.getStartTime() + "-" + t.getEndTime();
            }
        }
        for (ExamSupervision s : supervisions.findByProfessorId(p.getId())) {
            Exam e = s.getExam();
            if (e.getExamDate().equals(date) && "PLANNED".equals(e.getStatus()) && overlaps(e.getStartTime(), e.getEndTime(), start, end)) {
                return "Surveillance d'examen : " + e.getSubject().getName();
            }
        }
        for (StaffTask x : tasks.findByTaskDate(date)) {
            if (x.getProfessorId().equals(p.getId()) && ("ASSIGNED".equals(x.getStatus()) || "IN_PROGRESS".equals(x.getStatus()))
                    && x.getStartTime() != null && overlaps(x.getStartTime(), x.getEndTime(), start, end)) {
                return "Autre tâche : " + x.getTitle();
            }
        }
        return null;
    }

    private static void checkSlot(LocalTime start, LocalTime end) {
        if ((start == null) != (end == null)) {
            throw new BadRequestException("Give both the start and the end time, or none");
        }
        if (start != null && !end.isAfter(start)) {
            throw new BadRequestException("The end time must be after the start time");
        }
    }

    private static boolean overlaps(LocalTime s1, LocalTime e1, LocalTime s2, LocalTime e2) {
        return s1.isBefore(e2) && s2.isBefore(e1);
    }

    private List<TaskDto.TaskRow> rows(List<StaffTask> list) {
        Map<Long, Professor> byId = professors.findAllById(list.stream().map(StaffTask::getProfessorId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Professor::getId, p -> p));
        return list.stream().filter(t -> byId.containsKey(t.getProfessorId())).map(t -> new TaskDto.TaskRow(t.getId(), t.getTitle(),
                t.getDescription(), t.getTaskDate(), t.getStartTime(), t.getEndTime(), t.getProfessorId(),
                name(byId.get(t.getProfessorId())), t.getStatus(), t.getCreatedBy(), t.getCreatedAt(), t.getDoneAt(),
                t.getProfessorNote(), t.getCancelReason())).toList();
    }

    private void tell(Professor p, String message) {
        List<User> who = new ArrayList<>();
        who.add(p);
        notificationService.notifyUsers(who, NotificationType.TIMETABLE_CHANGE, message);
    }

    private static String slot(StaffTask t) {
        return t.getStartTime() == null ? "" : " de " + t.getStartTime() + " à " + t.getEndTime();
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }

    private Professor professor(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Professor).map(u -> (Professor) u)
                .orElseThrow(() -> new AccessDeniedException("Professor account required"));
    }

    private StaffTask own(String email, Long id) {
        Professor p = professor(email);
        StaffTask t = task(id);
        if (!t.getProfessorId().equals(p.getId())) {
            throw new AccessDeniedException("This task is not yours");
        }
        return t;
    }

    private StaffTask task(Long id) {
        return tasks.findById(id).orElseThrow(() -> new ResourceNotFoundException("Task not found"));
    }
}