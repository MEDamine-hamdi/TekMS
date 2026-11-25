package com.edunex.backend.service;

import com.edunex.backend.dto.ExamDto;
import com.edunex.backend.dto.SupervisionRequestDto;
import com.edunex.backend.entity.Exam;
import com.edunex.backend.entity.ExamSupervisionEvent;
import com.edunex.backend.entity.Professor;
import com.edunex.backend.entity.SupervisionRequest;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.enums.UserStatus;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AdministrationAgentRepository;
import com.edunex.backend.repository.ExamRepository;
import com.edunex.backend.repository.ExamSupervisionEventRepository;
import com.edunex.backend.repository.ExamSupervisionRepository;
import com.edunex.backend.repository.ProfessorRepository;
import com.edunex.backend.repository.SupervisionRequestRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** A vacataire asks, an agent decides. Only an approved request becomes a supervision. */
@Service
@RequiredArgsConstructor
public class SupervisionRequestService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final SupervisionRequestRepository requests;
    private final ExamService examService;
    private final ExamRepository examRepository;
    private final ExamSupervisionRepository supervisions;
    private final ExamSupervisionEventRepository events;
    private final ProfessorRepository professors;
    private final UserRepository userRepository;
    private final AdministrationAgentRepository agentRepository;
    private final NotificationService notificationService;

    // ---------- the professor ----------

    @Transactional
    public ExamDto.ExamItem request(String email, Long examId) {
        examService.checkRequestAllowed(email, examId);
        Professor p = professor(email);
        if (supervisions.findByExamIdAndProfessorId(examId, p.getId()).isPresent()) {
            throw new ConflictException("Already supervising this exam");
        }
        List<SupervisionRequest> mine = requests.findByProfessorIdOrderByCreatedAtDesc(p.getId());
        if (mine.stream().anyMatch(r -> r.getExamId().equals(examId) && "PENDING".equals(r.getStatus()))) {
            throw new ConflictException("You already asked to supervise this exam");
        }
        if (mine.stream().filter(r -> "PENDING".equals(r.getStatus())).count() >= 10) {
            throw new ConflictException("You already have 10 requests waiting for validation");
        }
        Exam e = exam(examId);
        SupervisionRequest r = new SupervisionRequest();
        r.setExamId(examId);
        r.setProfessorId(p.getId());
        requests.save(r);
        log(e, p, "REQUESTED", name(p), null);
        List<User> agents = new ArrayList<>();
        agentRepository.findAll().stream().filter(a -> a.getStatus() == UserStatus.ACTIVE).forEach(agents::add);
        if (!agents.isEmpty()) {
            notificationService.notifyUsers(agents, NotificationType.TIMETABLE_CHANGE, name(p) + " (vacataire) demande à surveiller l'examen "
                    + e.getSubject().getName() + " du " + e.getExamDate().format(DAY) + " : à valider.");
        }
        return examService.itemOf(examId);
    }

    /** Cancels a pending request, or withdraws a confirmed supervision (existing rule: 48 hours before). */
    @Transactional
    public void withdraw(String email, Long examId) {
        Professor p = professor(email);
        Optional<SupervisionRequest> pending = requests.findByProfessorIdOrderByCreatedAtDesc(p.getId()).stream()
                .filter(r -> r.getExamId().equals(examId) && "PENDING".equals(r.getStatus())).findFirst();
        if (pending.isPresent()) {
            pending.get().setStatus("CANCELLED");
            log(exam(examId), p, "REQUEST_CANCELLED", name(p), null);
            return;
        }
        examService.withdraw(email, examId);
    }

    @Transactional
    public List<SupervisionRequestDto.Row> mine(String email) {
        Professor p = professor(email);
        expire();
        return rows(requests.findByProfessorIdOrderByCreatedAtDesc(p.getId()).stream().limit(40).toList());
    }

    // ---------- the administration ----------

    @Transactional
    public List<SupervisionRequestDto.Row> list(String status) {
        expire();
        List<SupervisionRequest> all = requests.findAllByOrderByCreatedAtDesc();
        if (status != null && !status.isBlank()) {
            String s = status.trim().toUpperCase(Locale.ROOT);
            all = all.stream().filter(r -> r.getStatus().equals(s)).toList();
        }
        return rows(all);
    }

    @Transactional
    public SupervisionRequestDto.Row approve(Long id, String agentEmail) {
        SupervisionRequest r = request(id);
        if (!"PENDING".equals(r.getStatus())) {
            throw new ConflictException("This request was already processed");
        }
        examService.confirmVolunteer(r.getExamId(), r.getProfessorId(), agentEmail);
        r.setStatus("APPROVED");
        r.setDecidedAt(LocalDateTime.now());
        r.setDecidedBy(actor(agentEmail));
        Exam e = exam(r.getExamId());
        professors.findById(r.getProfessorId()).ifPresent(p -> tell(p, "Votre demande de surveillance a été validée : "
                + e.getSubject().getName() + " (" + e.getExamType() + ") le " + e.getExamDate().format(DAY) + " de " + e.getStartTime() + " à " + e.getEndTime()
                + (e.getRoom() != null ? ", salle " + e.getRoom() : "") + "."));
        return rows(List.of(r)).get(0);
    }

    @Transactional
    public SupervisionRequestDto.Row reject(Long id, String agentEmail, String reason) {
        SupervisionRequest r = request(id);
        if (!"PENDING".equals(r.getStatus())) {
            throw new ConflictException("This request was already processed");
        }
        r.setStatus("REJECTED");
        r.setDecidedAt(LocalDateTime.now());
        r.setDecidedBy(actor(agentEmail));
        r.setDecisionNote(reason.trim());
        Exam e = exam(r.getExamId());
        professors.findById(r.getProfessorId()).ifPresent(p -> {
            log(e, p, "REQUEST_REJECTED", actor(agentEmail), reason);
            tell(p, "Votre demande de surveillance de l'examen " + e.getSubject().getName() + " du " + e.getExamDate().format(DAY)
                    + " a été refusée. Motif : " + reason.trim());
        });
        return rows(List.of(r)).get(0);
    }

    // ---------- helpers ----------

    /** A request for an exam that is cancelled or already over cannot be decided any more. */
    private void expire() {
        List<SupervisionRequest> pending = requests.findAllByOrderByCreatedAtDesc().stream().filter(r -> "PENDING".equals(r.getStatus())).toList();
        if (pending.isEmpty()) {
            return;
        }
        Map<Long, Exam> exams = examRepository.findAllById(pending.stream().map(SupervisionRequest::getExamId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Exam::getId, e -> e));
        LocalDateTime now = LocalDateTime.now();
        for (SupervisionRequest r : pending) {
            Exam e = exams.get(r.getExamId());
            if (e == null || !"PLANNED".equals(e.getStatus()) || LocalDateTime.of(e.getExamDate(), e.getStartTime()).isBefore(now)) {
                r.setStatus("EXPIRED");
            }
        }
    }

    private List<SupervisionRequestDto.Row> rows(List<SupervisionRequest> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<Long, Exam> exams = examRepository.findAllById(list.stream().map(SupervisionRequest::getExamId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Exam::getId, e -> e));
        Map<Long, Professor> profs = professors.findAllById(list.stream().map(SupervisionRequest::getProfessorId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Professor::getId, p -> p));
        List<SupervisionRequestDto.Row> out = new ArrayList<>();
        for (SupervisionRequest r : list) {
            Exam e = exams.get(r.getExamId());
            Professor p = profs.get(r.getProfessorId());
            if (e == null || p == null) {
                continue;
            }
            out.add(new SupervisionRequestDto.Row(r.getId(), e.getId(), e.getSubject().getName(), e.getExamType(), e.getExamDate(),
                    e.getStartTime(), e.getEndTime(), e.getRoom(), e.getSupervisorsNeeded(), supervisions.findByExamId(e.getId()).size(),
                    p.getId(), name(p), p.getEmail(), r.getStatus(), r.getCreatedAt(), r.getDecidedBy(), r.getDecidedAt(), r.getDecisionNote()));
        }
        return out;
    }

    private void log(Exam e, Professor p, String action, String actor, String reason) {
        ExamSupervisionEvent ev = new ExamSupervisionEvent();
        ev.setExamId(e.getId());
        ev.setExamLabel(e.getSubject().getName() + " (" + e.getExamType() + ") " + e.getExamDate() + " " + e.getStartTime());
        ev.setProfessorId(p.getId());
        ev.setProfessorName(name(p));
        ev.setAction(action);
        ev.setActor(actor);
        ev.setReason(reason == null || reason.isBlank() ? null : reason.trim());
        events.save(ev);
    }

    private void tell(Professor p, String message) {
        List<User> who = new ArrayList<>();
        who.add(p);
        notificationService.notifyUsers(who, NotificationType.TIMETABLE_CHANGE, message);
    }

    private Exam exam(Long id) {
        return examRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Exam not found"));
    }

    private SupervisionRequest request(Long id) {
        return requests.findById(id).orElseThrow(() -> new ResourceNotFoundException("Request not found"));
    }

    private Professor professor(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Professor).map(u -> (Professor) u)
                .orElseThrow(() -> new AccessDeniedException("Professor account required"));
    }

    private String actor(String email) {
        return userRepository.findByEmail(email).map(SupervisionRequestService::name).orElse(email);
    }

    private static String name(User u) {
        return u.getFirstName() + " " + u.getLastName();
    }
}