package com.edunex.backend.service;

import com.edunex.backend.dto.InternshipDocDto;
import com.edunex.backend.entity.Internship;
import com.edunex.backend.entity.InternshipDocument;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.User;
import com.edunex.backend.enums.NotificationType;
import com.edunex.backend.enums.UserStatus;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AdministrationAgentRepository;
import com.edunex.backend.repository.InternshipDocumentRepository;
import com.edunex.backend.repository.InternshipRepository;
import com.edunex.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InternshipDocumentService {

    public record FileData(Resource resource, String filename) {
    }

    private final InternshipDocumentRepository documents;
    private final InternshipRepository internships;
    private final UserRepository userRepository;
    private final AdministrationAgentRepository agentRepository;
    private final NotificationService notificationService;
    private final FileStorage fileStorage;

    // ---------- the student ----------

    @Transactional(readOnly = true)
    public List<InternshipDocDto.Item> mine(String email) {
        Student s = student(email);
        Map<Long, List<InternshipDocument>> docs = documents.findByStudentId(s.getId()).stream()
                .collect(Collectors.groupingBy(InternshipDocument::getInternshipId));
        return internships.findByStudentIdOrderByStartDateDesc(s.getId()).stream()
                .map(i -> new InternshipDocDto.Item(i.getId(), i.getTitle(), i.getCompany(), i.getStartDate(), i.getEndDate(), finished(i),
                        docs.getOrDefault(i.getId(), List.of()).stream().map(InternshipDocumentService::view).toList()))
                .toList();
    }

    @Transactional
    public InternshipDocDto.DocView upload(String email, Long internshipId, String kindRaw, MultipartFile file) {
        Student s = student(email);
        Internship i = internships.findById(internshipId).orElseThrow(() -> new ResourceNotFoundException("Internship not found"));
        if (!i.getStudent().getId().equals(s.getId())) {
            throw new AccessDeniedException("This is not your internship");
        }
        if (!finished(i)) {
            throw new ConflictException("The documents can be sent once the internship is finished");
        }
        String kind = kindRaw == null ? "" : kindRaw.trim().toUpperCase(Locale.ROOT);
        if (!kind.equals("ATTESTATION") && !kind.equals("REPORT")) {
            throw new BadRequestException("The document is an ATTESTATION or a REPORT");
        }
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("The file is required");
        }
        String name = checkFile(kind, file);
        InternshipDocument d = documents.findByInternshipIdAndKind(internshipId, kind).orElseGet(InternshipDocument::new);
        if ("ACCEPTED".equals(d.getStatus()) && d.getId() != null) {
            throw new ConflictException("This document was already accepted");
        }
        String old = d.getFileKey();
        d.setInternshipId(internshipId);
        d.setStudentId(s.getId());
        d.setKind(kind);
        d.setStatus("SUBMITTED");
        d.setFileKey(fileStorage.store(file));
        d.setFileName(name);
        d.setSubmittedAt(LocalDateTime.now());
        d.setReviewedBy(null);
        d.setReviewedAt(null);
        d.setReviewNote(null);
        d = documents.save(d);
        if (old != null) {
            fileStorage.delete(old);
        }
        List<User> agents = new ArrayList<>();
        agentRepository.findAll().stream().filter(a -> a.getStatus() == UserStatus.ACTIVE).forEach(agents::add);
        if (!agents.isEmpty()) {
            notificationService.notifyUsers(agents, NotificationType.INTERNSHIP, s.getFirstName() + " " + s.getLastName() + " a déposé "
                    + ("REPORT".equals(kind) ? "son rapport de stage" : "son attestation de stage") + " (« " + i.getTitle() + " »).");
        }
        return view(d);
    }

    @Transactional(readOnly = true)
    public FileData myFile(String email, Long id) {
        Student s = student(email);
        InternshipDocument d = document(id);
        if (!d.getStudentId().equals(s.getId())) {
            throw new AccessDeniedException("Not your document");
        }
        return file(d);
    }

    // ---------- the administration ----------

    @Transactional(readOnly = true)
    public List<InternshipDocDto.AdminRow> list(String status) {
        List<InternshipDocument> all = documents.findAllByOrderBySubmittedAtDesc();
        if (status != null && !status.isBlank()) {
            String st = status.trim().toUpperCase(Locale.ROOT);
            all = all.stream().filter(d -> d.getStatus().equals(st)).toList();
        }
        Map<Long, Internship> byId = internships.findAllById(all.stream().map(InternshipDocument::getInternshipId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Internship::getId, x -> x));
        return all.stream().filter(d -> byId.containsKey(d.getInternshipId())).map(d -> {
            Internship i = byId.get(d.getInternshipId());
            Student s = i.getStudent();
            return new InternshipDocDto.AdminRow(d.getId(), d.getKind(), d.getStatus(), s.getFirstName() + " " + s.getLastName(), s.getStudentNumber(),
                    i.getId(), i.getTitle(), i.getCompany(), d.getFileName(), d.getSubmittedAt(), d.getReviewedBy(), d.getReviewedAt(), d.getReviewNote());
        }).toList();
    }

    @Transactional(readOnly = true)
    public FileData adminFile(Long id) {
        return file(document(id));
    }

    @Transactional
    public void accept(Long id, String agentEmail, String note) {
        InternshipDocument d = document(id);
        decide(d, agentEmail, "ACCEPTED", note);
        tell(d, "Votre " + label(d) + " a été accepté(e).");
    }

    @Transactional
    public void reject(Long id, String agentEmail, String reason) {
        InternshipDocument d = document(id);
        decide(d, agentEmail, "REJECTED", reason);
        tell(d, "Votre " + label(d) + " a été refusé(e). Motif : " + reason.trim() + ". Vous pouvez en déposer une nouvelle version.");
    }

    // ---------- helpers ----------

    private void decide(InternshipDocument d, String agentEmail, String status, String note) {
        if (!"SUBMITTED".equals(d.getStatus())) {
            throw new ConflictException("This document was already processed");
        }
        User agent = userRepository.findByEmail(agentEmail).orElseThrow(() -> new AccessDeniedException("Unknown user"));
        d.setStatus(status);
        d.setReviewedBy(agent.getFirstName() + " " + agent.getLastName());
        d.setReviewedAt(LocalDateTime.now());
        d.setReviewNote(note == null || note.isBlank() ? null : note.trim());
    }

    private void tell(InternshipDocument d, String message) {
        userRepository.findById(d.getStudentId()).ifPresent(s -> {
            List<User> who = new ArrayList<>();
            who.add(s);
            notificationService.notifyUsers(who, NotificationType.INTERNSHIP, message);
        });
    }

    private static String label(InternshipDocument d) {
        return "REPORT".equals(d.getKind()) ? "rapport de stage" : "attestation de stage";
    }

    private static boolean finished(Internship i) {
        return i.getEndDate() != null && !i.getEndDate().isAfter(LocalDate.now());
    }

    private static InternshipDocDto.DocView view(InternshipDocument d) {
        return new InternshipDocDto.DocView(d.getId(), d.getKind(), d.getStatus(), d.getFileName(), d.getSubmittedAt(), d.getReviewedBy(),
                d.getReviewedAt(), d.getReviewNote());
    }

    private FileData file(InternshipDocument d) {
        if (d.getFileKey() == null) {
            throw new ResourceNotFoundException("No file");
        }
        return new FileData(fileStorage.load(d.getFileKey()), d.getFileName() == null ? "document" : d.getFileName());
    }

    private static String checkFile(String kind, MultipartFile file) {
        String original = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String name = original.substring(Math.max(original.lastIndexOf('/'), original.lastIndexOf('\\')) + 1).trim();
        if (name.isEmpty()) {
            name = "document";
        }
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        boolean report = "REPORT".equals(kind);
        Set<String> allowed = report ? Set.of("pdf") : Set.of("pdf", "png", "jpg", "jpeg");
        long max = report ? 25L * 1024 * 1024 : 10L * 1024 * 1024;
        if (file.getSize() > max || !allowed.contains(ext) || !signatureOk(ext, file)) {
            throw new BadRequestException(report ? "The report must be a PDF of 25 MB maximum" : "The attestation must be a PDF, PNG or JPG of 10 MB maximum");
        }
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    private static boolean signatureOk(String ext, MultipartFile file) {
        byte[] h = new byte[8];
        int n;
        try (InputStream in = file.getInputStream()) {
            n = in.readNBytes(h, 0, h.length);
        } catch (IOException e) {
            return false;
        }
        switch (ext) {
            case "pdf":
                return n >= 4 && h[0] == '%' && h[1] == 'P' && h[2] == 'D' && h[3] == 'F';
            case "png":
                return n >= 4 && (h[0] & 0xFF) == 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G';
            case "jpg":
            case "jpeg":
                return n >= 3 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8 && (h[2] & 0xFF) == 0xFF;
            default:
                return false;
        }
    }

    private Student student(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Student).map(u -> (Student) u)
                .orElseThrow(() -> new AccessDeniedException("Student account required"));
    }

    private InternshipDocument document(Long id) {
        return documents.findById(id).orElseThrow(() -> new ResourceNotFoundException("Document not found"));
    }
}