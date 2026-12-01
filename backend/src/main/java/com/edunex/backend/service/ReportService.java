package com.edunex.backend.service;

import com.edunex.backend.entity.AcademicAudit;
import com.edunex.backend.entity.AnnualResultSet;
import com.edunex.backend.entity.AnnualStudentResult;
import com.edunex.backend.entity.ClassResult;
import com.edunex.backend.entity.ExamSession;
import com.edunex.backend.entity.RetakeEntry;
import com.edunex.backend.entity.RetakeRules;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.SessionResult;
import com.edunex.backend.entity.Student;
import com.edunex.backend.entity.StudentResult;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.AcademicAuditRepository;
import com.edunex.backend.repository.AnnualResultSetRepository;
import com.edunex.backend.repository.AnnualStudentResultRepository;
import com.edunex.backend.repository.ClassResultRepository;
import com.edunex.backend.repository.ExamSessionRepository;
import com.edunex.backend.repository.RetakeEntryRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.SessionResultRepository;
import com.edunex.backend.repository.StudentRepository;
import com.edunex.backend.repository.StudentResultRepository;
import com.edunex.backend.repository.SubjectRepository;
import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** The reports of the administration: class grades, baskets, retake eligibility, final examinations, deliberation. */
@Service
@RequiredArgsConstructor
public class ReportService {

    private record Row(Student student, SemesterResult result) {
    }

    private record Loaded(ClassResult classResult, List<Row> rows) {
    }

    private static final class Agg {
        String name;
        double threshold;
        int validated;
        int notValidated;
        int pending;
        double sum;
        int counted;
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final ExamSessionRepository sessions;
    private final SessionResultRepository sessionResults;
    private final RetakeEntryRepository retakeEntries;
    private final AnnualResultSetRepository annualSets;
    private final AnnualStudentResultRepository annualRows;
    private final AcademicAuditRepository auditRepository;
    private final StudentRepository studentRepository;
    private final SubjectRepository subjectRepository;
    private final SchoolClassRepository classRepository;
    private final AcademicRulesService rulesService;
    private final RetakeService retakeService;
    private final InstitutionName institution;

    @Transactional
    public TranscriptService.Pdf report(String type, Long classId, String semester, Long sessionId) {
        return switch (type) {
            case "class-grades" -> classGrades(classId, semester(semester));
            case "baskets" -> baskets(classId, semester(semester));
            case "retake-eligibility" -> eligibility(classId, semester(semester));
            case "final" -> finalReport(classId, semester(semester), sessionId);
            case "deliberation" -> deliberation(classId, semesterOrYear(semester));
            default -> throw new BadRequestException("Unknown report");
        };
    }

    // ====================================================== 1. class grades

    private TranscriptService.Pdf classGrades(Long classId, String sem) {
        SchoolClass c = schoolClass(classId);
        Loaded l = load(classId, sem);
        int d = rulesService.get().getDecimals();
        List<BasketResult> columns = l.rows().get(0).result().baskets();
        List<String> headers = new ArrayList<>(List.of("Étudiant", "N°"));
        columns.forEach(b -> headers.add(b.name()));
        headers.addAll(List.of("Moyenne", "Crédits", "Statut"));
        float[] widths = new float[headers.size()];
        for (int i = 0; i < widths.length; i++) {
            widths[i] = i == 0 ? 22 : (i == 1 ? 10 : (i >= widths.length - 3 ? 10 : 12));
        }
        List<List<String>> rows = new ArrayList<>();
        for (Row r : l.rows()) {
            List<String> line = new ArrayList<>(List.of(name(r.student()), nz(r.student().getStudentNumber())));
            for (BasketResult b : r.result().baskets()) {
                line.add(PdfBuilder.num(b.average(), d) + " " + short3(b.status()));
            }
            line.add(PdfBuilder.num(r.result().average(), d));
            line.add(r.result().creditsObtained() + "/" + r.result().creditsTotal());
            line.add(PdfBuilder.verdict(r.result().status()));
            rows.add(line);
        }
        PdfBuilder pdf = start(true, "Relevé des notes de la classe", c, "Semestre " + sem.substring(1), l.classResult().getStatus());
        stats(pdf, l.rows());
        pdf.table(widths, headers, rows);
        return new TranscriptService.Pdf("notes-classe-" + TranscriptService.slug(c.getName()) + "-" + sem.toLowerCase(Locale.ROOT) + ".pdf", pdf.build());
    }

    // ====================================================== 2. basket validation

    private TranscriptService.Pdf baskets(Long classId, String sem) {
        SchoolClass c = schoolClass(classId);
        Loaded l = load(classId, sem);
        int d = rulesService.get().getDecimals();
        Map<Long, Agg> aggs = new LinkedHashMap<>();
        for (Row r : l.rows()) {
            for (BasketResult b : r.result().baskets()) {
                Agg a = aggs.computeIfAbsent(b.id(), k -> {
                    Agg x = new Agg();
                    x.name = b.name();
                    x.threshold = b.threshold();
                    return x;
                });
                switch (b.status()) {
                    case "VALIDATED" -> a.validated++;
                    case "NOT_VALIDATED" -> a.notValidated++;
                    default -> a.pending++;
                }
                if (b.average() != null) {
                    a.sum += b.average();
                    a.counted++;
                }
            }
        }
        PdfBuilder pdf = start(true, "Validation des paniers", c, "Semestre " + sem.substring(1), l.classResult().getStatus());
        List<List<String>> summary = new ArrayList<>();
        for (Agg a : aggs.values()) {
            int total = a.validated + a.notValidated + a.pending;
            summary.add(List.of(a.name, PdfBuilder.n(a.threshold), a.counted == 0 ? "-" : PdfBuilder.num(a.sum / a.counted, d), String.valueOf(a.validated),
                    String.valueOf(a.notValidated), String.valueOf(a.pending), total == 0 ? "-" : Math.round(100.0 * a.validated / total) + " %"));
        }
        pdf.table(new float[]{30, 10, 14, 12, 12, 12, 12}, List.of("Panier", "Seuil", "Moyenne de la classe", "Validés", "Non validés", "En attente", "Taux de validation"), summary);
        for (Map.Entry<Long, Agg> e : aggs.entrySet()) {
            List<List<String>> issues = new ArrayList<>();
            for (Row r : l.rows()) {
                for (BasketResult b : r.result().baskets()) {
                    if (b.id() == e.getKey() && !"VALIDATED".equals(b.status())) {
                        issues.add(List.of(name(r.student()), nz(r.student().getStudentNumber()), PdfBuilder.num(b.average(), d), PdfBuilder.verdict(b.status())));
                    }
                }
            }
            if (!issues.isEmpty()) {
                pdf.bold("Panier « " + e.getValue().name + " » : étudiants non validés ou en attente");
                pdf.table(new float[]{40, 20, 20, 20}, List.of("Étudiant", "N°", "Moyenne du panier", "Statut"), issues);
            }
        }
        return new TranscriptService.Pdf("paniers-" + TranscriptService.slug(c.getName()) + "-" + sem.toLowerCase(Locale.ROOT) + ".pdf", pdf.build());
    }

    // ====================================================== 3. retake eligibility

    private TranscriptService.Pdf eligibility(Long classId, String sem) {
        SchoolClass c = schoolClass(classId);
        Loaded l = load(classId, sem);
        int d = rulesService.get().getDecimals();
        RetakeRules rr = retakeService.rules();
        List<List<String>> rows = new ArrayList<>();
        Set<Long> students = new java.util.HashSet<>();
        for (Row r : l.rows()) {
            for (RetakeLogic.Candidate cand : RetakeLogic.eligible(r.result(), rr.getEligibility(), rr.getMaxSubjects())) {
                students.add(r.student().getId());
                rows.add(List.of(name(r.student()), nz(r.student().getStudentNumber()), cand.subjectName(), cand.basketName(), PdfBuilder.num(cand.average(), d), cand.reason()));
            }
        }
        PdfBuilder pdf = start(true, "Liste des étudiants éligibles au rattrapage", c, "Semestre " + sem.substring(1), l.classResult().getStatus());
        pdf.pair("Règle d'éligibilité", eligibilityLabel(rr.getEligibility()) + (rr.getMaxSubjects() == null ? "" : " (maximum " + rr.getMaxSubjects() + " matière(s) par étudiant)"));
        pdf.pair("Étudiants concernés", students.size() + " - matières à repasser : " + rows.size());
        pdf.table(new float[]{22, 10, 20, 18, 10, 30}, List.of("Étudiant", "N°", "Matière", "Panier", "Moyenne", "Motif"), rows);
        return new TranscriptService.Pdf("eligibles-rattrapage-" + TranscriptService.slug(c.getName()) + "-" + sem.toLowerCase(Locale.ROOT) + ".pdf", pdf.build());
    }

    // ====================================================== 4. final examinations (after the retake)

    private TranscriptService.Pdf finalReport(Long classId, String sem, Long sessionId) {
        SchoolClass c = schoolClass(classId);
        ExamSession s = null;
        if (sessionId != null) {
            s = sessions.findById(sessionId).orElseThrow(() -> new ResourceNotFoundException("Session not found"));
        } else {
            for (ExamSession x : sessions.findByClassIdAndSemesterOrderByStartDateDesc(classId, sem)) {
                if ("RETAKE".equals(x.getType()) && !sessionResults.findBySessionId(x.getId()).isEmpty()) {
                    s = x;
                    break;
                }
            }
        }
        if (s == null || !s.getClassId().equals(classId) || !s.getSemester().equals(sem)) {
            throw new ConflictException("No closed retake session found for this class and semester");
        }
        List<SessionResult> results = sessionResults.findBySessionId(s.getId());
        if (results.isEmpty()) {
            throw new ConflictException("The retake session is not closed yet");
        }
        int d = rulesService.get().getDecimals();
        Map<Long, Student> students = studentRepository.findAllById(results.stream().map(SessionResult::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, x -> x));
        List<RetakeEntry> entries = retakeEntries.findBySessionId(s.getId());
        Map<Long, Subject> subjects = subjectRepository.findAllById(entries.stream().map(RetakeEntry::getSubjectId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Subject::getId, x -> x));
        List<List<String>> rows = new ArrayList<>();
        results.stream().filter(r -> students.containsKey(r.getStudentId()))
                .sorted(Comparator.comparing((SessionResult r) -> name(students.get(r.getStudentId()))))
                .forEach(r -> rows.add(List.of(name(students.get(r.getStudentId())), nz(students.get(r.getStudentId()).getStudentNumber()),
                        PdfBuilder.num(r.getPreviousAverage(), d), PdfBuilder.verdict(r.getPreviousStatus()), PdfBuilder.num(r.getSemesterAverage(), d),
                        PdfBuilder.verdict(r.getStatus()))));
        List<List<String>> detail = new ArrayList<>();
        entries.stream().filter(e -> students.containsKey(e.getStudentId()) && subjects.containsKey(e.getSubjectId()))
                .sorted(Comparator.comparing((RetakeEntry e) -> name(students.get(e.getStudentId()))).thenComparing(e -> subjects.get(e.getSubjectId()).getName()))
                .forEach(e -> detail.add(List.of(name(students.get(e.getStudentId())), subjects.get(e.getSubjectId()).getName(), PdfBuilder.num(e.getOriginalGrade(), d),
                        "ABSENT".equals(e.getParticipation()) ? "Absent" : PdfBuilder.num(e.getGrade(), d), PdfBuilder.num(e.getFinalGrade(), d))));
        boolean provisional = !"APPROVED".equals(s.getStatus()) && !"PUBLISHED".equals(s.getStatus());
        PdfBuilder pdf = start(true, "Rapport final des examens (après rattrapage)", c, "Semestre " + sem.substring(1) + " - " + s.getName(), s.getStatus(), provisional);
        pdf.heading("Moyennes du semestre avant et après le rattrapage");
        pdf.table(new float[]{28, 12, 18, 14, 14, 14}, List.of("Étudiant", "N°", "Avant", "Statut avant", "Après", "Statut après"), rows);
        pdf.heading("Détail des examens de rattrapage");
        pdf.table(new float[]{28, 28, 14, 16, 14}, List.of("Étudiant", "Matière", "Note d'origine", "Rattrapage", "Note retenue"), detail);
        return new TranscriptService.Pdf("rapport-final-" + TranscriptService.slug(c.getName()) + "-" + sem.toLowerCase(Locale.ROOT) + ".pdf", pdf.build());
    }

    // ====================================================== 5. deliberation report (PV)

    private TranscriptService.Pdf deliberation(Long classId, String key) {
        SchoolClass c = schoolClass(classId);
        int d = rulesService.get().getDecimals();
        List<AcademicAudit> audit = auditRepository.findTop50ByClassIdAndSemesterOrderByAtDesc(classId, key);
        PdfBuilder pdf;
        if ("YEAR".equals(key)) {
            AnnualResultSet set = annualSets.findByClassId(classId).orElseThrow(() -> new ConflictException("No annual results calculated yet"));
            List<AnnualStudentResult> list = annualRows.findBySetId(set.getId());
            Map<Long, Student> students = studentRepository.findAllById(list.stream().map(AnnualStudentResult::getStudentId).collect(Collectors.toSet()))
                    .stream().collect(Collectors.toMap(Student::getId, x -> x));
            boolean provisional = !"APPROVED".equals(set.getStatus()) && !"PUBLISHED".equals(set.getStatus());
            pdf = start(false, "Procès-verbal de délibération annuelle", c, "Année", set.getStatus(), provisional);
            timeline(pdf, set.getCalculatedAt() == null ? null : set.getCalculatedAt().format(STAMP), set.getCalculatedBy(),
                    set.getSubmittedAt() == null ? null : set.getSubmittedAt().format(STAMP), set.getApprovedAt() == null ? null : set.getApprovedAt().format(STAMP),
                    set.getApprovedBy(), set.getPublishedAt() == null ? null : set.getPublishedAt().format(STAMP), set.getPublishedBy());
            long ok = list.stream().filter(r -> "VALIDATED".equals(r.getStatus())).count();
            long ko = list.stream().filter(r -> "NOT_VALIDATED".equals(r.getStatus())).count();
            pdf.pair("Résultats", list.size() + " étudiants - validés : " + ok + " - non validés : " + ko + " - en attente : " + (list.size() - ok - ko));
            List<List<String>> rows = new ArrayList<>();
            list.stream().filter(r -> students.containsKey(r.getStudentId())).sorted(Comparator.comparing((AnnualStudentResult r) -> name(students.get(r.getStudentId()))))
                    .forEach(r -> {
                        AnnualService.Stored st = MAPPER.readValue(r.getDetails(), AnnualService.Stored.class);
                        AnnualResult a = st.annual();
                        rows.add(List.of(name(students.get(r.getStudentId())), nz(students.get(r.getStudentId()).getStudentNumber()),
                                PdfBuilder.num(st.s1() == null ? null : st.s1().average(), d), PdfBuilder.num(st.s2() == null ? null : st.s2().average(), d),
                                PdfBuilder.num(a.average(), d), a.creditsObtained() + "/" + a.creditsTotal(), PdfBuilder.verdict(a.status())));
                    });
            pdf.table(new float[]{28, 12, 12, 12, 14, 10, 14}, List.of("Étudiant", "N°", "Sem. 1", "Sem. 2", "Annuelle", "Crédits", "Statut"), rows);
        } else {
            Loaded l = load(classId, key);
            ClassResult cr = l.classResult();
            boolean provisional = !"APPROVED".equals(cr.getStatus()) && !"PUBLISHED".equals(cr.getStatus());
            pdf = start(false, "Procès-verbal de délibération", c, "Semestre " + key.substring(1), cr.getStatus(), provisional);
            timeline(pdf, cr.getCalculatedAt() == null ? null : cr.getCalculatedAt().format(STAMP), cr.getCalculatedBy(),
                    cr.getSubmittedAt() == null ? null : cr.getSubmittedAt().format(STAMP), cr.getApprovedAt() == null ? null : cr.getApprovedAt().format(STAMP),
                    cr.getApprovedBy(), cr.getPublishedAt() == null ? null : cr.getPublishedAt().format(STAMP), cr.getPublishedBy());
            stats(pdf, l.rows());
            List<List<String>> rows = new ArrayList<>();
            for (Row r : l.rows()) {
                rows.add(List.of(name(r.student()), nz(r.student().getStudentNumber()), PdfBuilder.num(r.result().average(), d),
                        r.result().creditsObtained() + "/" + r.result().creditsTotal(), PdfBuilder.verdict(r.result().status())));
            }
            pdf.table(new float[]{36, 16, 16, 14, 18}, List.of("Étudiant", "N°", "Moyenne", "Crédits", "Statut"), rows);
        }
        pdf.heading("Journal des opérations");
        List<List<String>> log = new ArrayList<>();
        for (AcademicAudit a : audit) {
            log.add(List.of(a.getAt().format(STAMP), a.getAction(), a.getActor() == null ? "-" : a.getActor(), a.getDetails() == null ? "" : a.getDetails()));
        }
        pdf.table(new float[]{18, 22, 22, 38}, List.of("Date", "Action", "Acteur", "Détails"), log);
        pdf.signatures(List.of("Le président du jury", "Le secrétaire", "Le responsable de l'administration"));
        return new TranscriptService.Pdf("pv-deliberation-" + TranscriptService.slug(c.getName()) + "-" + key.toLowerCase(Locale.ROOT) + ".pdf", pdf.build());
    }

    // ====================================================== helpers

    private void timeline(PdfBuilder pdf, String calculatedAt, String calculatedBy, String submittedAt, String approvedAt, String approvedBy, String publishedAt, String publishedBy) {
        pdf.pair("Calcul", calculatedAt == null ? "-" : calculatedAt + " par " + nz(calculatedBy));
        pdf.pair("Soumission à la délibération", submittedAt == null ? "-" : submittedAt);
        pdf.pair("Approbation", approvedAt == null ? "-" : approvedAt + " par " + nz(approvedBy));
        pdf.pair("Publication", publishedAt == null ? "-" : publishedAt + " par " + nz(publishedBy));
    }

    private void stats(PdfBuilder pdf, List<Row> rows) {
        int d = rulesService.get().getDecimals();
        long ok = rows.stream().filter(r -> "VALIDATED".equals(r.result().status())).count();
        long ko = rows.stream().filter(r -> "NOT_VALIDATED".equals(r.result().status())).count();
        List<Double> avgs = rows.stream().map(r -> r.result().average()).filter(x -> x != null).toList();
        String summary = rows.size() + " étudiants - validés : " + ok + " - non validés : " + ko + " - en attente : " + (rows.size() - ok - ko);
        if (!avgs.isEmpty()) {
            summary += " - moyenne de la classe : " + PdfBuilder.num(avgs.stream().mapToDouble(Double::doubleValue).average().orElse(0), d)
                    + " (min " + PdfBuilder.num(avgs.stream().mapToDouble(Double::doubleValue).min().orElse(0), d)
                    + ", max " + PdfBuilder.num(avgs.stream().mapToDouble(Double::doubleValue).max().orElse(0), d) + ")";
        }
        pdf.pair("Résultats", summary);
    }

    private PdfBuilder start(boolean landscape, String title, SchoolClass c, String period, String status) {
        return start(landscape, title, c, period, status, !"APPROVED".equals(status) && !"PUBLISHED".equals(status));
    }

    private PdfBuilder start(boolean landscape, String title, SchoolClass c, String period, String status, boolean provisional) {
        PdfBuilder pdf = new PdfBuilder(landscape, title + " - " + c.getName() + " - généré le " + LocalDate.now().format(DAY), provisional ? "PROVISOIRE" : null);
        pdf.title(institution.get());
        pdf.subtitle(title);
        pdf.pair("Classe", c.getName() + (c.getLevel() == null || c.getLevel().isBlank() ? "" : " (" + c.getLevel() + ")"));
        pdf.pair("Année universitaire", c.getAcademicYear());
        pdf.pair("Période", period);
        pdf.pair("État des résultats", PdfBuilder.verdict(status) + (provisional ? " (document provisoire)" : ""));
        return pdf;
    }

    private Loaded load(Long classId, String sem) {
        ClassResult cr = classResults.findByClassIdAndSemester(classId, sem).orElseThrow(() -> new ConflictException("No results calculated yet for this class and semester"));
        if ("DRAFT".equals(cr.getStatus())) {
            throw new ConflictException("No results calculated yet for this class and semester");
        }
        List<StudentResult> list = studentResults.findByClassResultId(cr.getId());
        Map<Long, Student> students = studentRepository.findAllById(list.stream().map(StudentResult::getStudentId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(Student::getId, x -> x));
        List<Row> rows = new ArrayList<>();
        for (StudentResult sr : list) {
            Student s = students.get(sr.getStudentId());
            if (s != null) {
                rows.add(new Row(s, MAPPER.readValue(sr.getDetails(), SemesterResult.class)));
            }
        }
        if (rows.isEmpty()) {
            throw new ConflictException("No results calculated yet for this class and semester");
        }
        rows.sort(Comparator.comparing((Row r) -> name(r.student())));
        return new Loaded(cr, rows);
    }

    private static String short3(String status) {
        return switch (status) {
            case "VALIDATED" -> "(V)";
            case "NOT_VALIDATED" -> "(NV)";
            default -> "(att.)";
        };
    }

    private static String eligibilityLabel(String mode) {
        return switch (mode) {
            case "ALL_SUBJECTS_OF_FAILED_BASKETS" -> "toutes les matières d'un panier non validé";
            case "BELOW_THRESHOLD_IF_SEMESTER_FAILED" -> "matières sous le seuil si le semestre n'est pas validé";
            default -> "matières sous le seuil dans un panier non validé";
        };
    }

    private static String semester(String s) {
        String v = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
        if (!v.equals("S1") && !v.equals("S2")) {
            throw new BadRequestException("The semester is S1 or S2");
        }
        return v;
    }

    private static String semesterOrYear(String s) {
        String v = s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
        return v.equals("YEAR") ? v : semester(v);
    }

    private static String name(Student s) {
        return s.getFirstName() + " " + s.getLastName();
    }

    private static String nz(String s) {
        return s == null ? "-" : s;
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }
}