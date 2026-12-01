package com.edunex.backend.service;

import com.edunex.backend.entity.AcademicRules;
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
import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.Component;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectResult;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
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
import java.util.stream.Collectors;

/** The transcript (relevé de notes) of a student for a class. Students only get what is published. */
@Service
@RequiredArgsConstructor
public class TranscriptService {

    public record Pdf(String filename, byte[] bytes) {
    }

    public record ClassOption(Long classId, String className, String academicYear) {
    }

    private record Item(String semester, SemesterResult result, String source, boolean published) {
    }

    private static final JsonMapper MAPPER = JsonMapper.builder().build();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ClassResultRepository classResults;
    private final StudentResultRepository studentResults;
    private final ExamSessionRepository sessions;
    private final SessionResultRepository sessionResults;
    private final AnnualResultSetRepository annualSets;
    private final AnnualStudentResultRepository annualRows;
    private final StudentRepository studentRepository;
    private final SchoolClassRepository classRepository;
    private final UserRepository userRepository;
    private final AcademicRulesService rulesService;
    private final InstitutionName institution;

    @Transactional(readOnly = true)
    public List<ClassOption> available(String email) {
        Student st = student(email);
        Map<Long, ClassOption> out = new LinkedHashMap<>();
        for (StudentResult sr : studentResults.findByStudentId(st.getId())) {
            ClassResult cr = classResults.findById(sr.getClassResultId()).orElse(null);
            if (cr != null && "PUBLISHED".equals(cr.getStatus())) {
                add(out, cr.getClassId());
            }
        }
        for (AnnualStudentResult r : annualRows.findByStudentId(st.getId())) {
            AnnualResultSet set = annualSets.findById(r.getSetId()).orElse(null);
            if (set != null && "PUBLISHED".equals(set.getStatus())) {
                add(out, set.getClassId());
            }
        }
        return out.values().stream().sorted(Comparator.comparing(ClassOption::academicYear).reversed()).toList();
    }

    @Transactional
    public Pdf forStudent(String email, Long classId) {
        return build(student(email), schoolClass(classId), true);
    }

    @Transactional
    public Pdf forAdmin(Long studentId, Long classId) {
        Student st = studentRepository.findById(studentId).orElseThrow(() -> new ResourceNotFoundException("Student not found"));
        return build(st, schoolClass(classId), false);
    }

    // ---------------------------------------------------------------

    private Pdf build(Student st, SchoolClass c, boolean official) {
        AcademicRules rules = rulesService.get();
        int d = rules.getDecimals();
        double scale = rules.getGradingScale();
        List<Item> items = new ArrayList<>();
        for (String sem : List.of("S1", "S2")) {
            Item it = semesterItem(st.getId(), c.getId(), sem, official);
            if (it != null) {
                items.add(it);
            }
        }
        AnnualResult annual = null;
        boolean annualPublished = false;
        AnnualResultSet set = annualSets.findByClassId(c.getId()).orElse(null);
        if (set != null && (official ? "PUBLISHED".equals(set.getStatus()) : !"DRAFT".equals(set.getStatus()))) {
            AnnualStudentResult row = annualRows.findBySetIdAndStudentId(set.getId(), st.getId()).orElse(null);
            if (row != null) {
                annual = MAPPER.readValue(row.getDetails(), AnnualService.Stored.class).annual();
                annualPublished = "PUBLISHED".equals(set.getStatus());
            }
        }
        if (items.isEmpty() && annual == null) {
            throw new ResourceNotFoundException("No results available for this class");
        }
        boolean provisional = !official && (items.stream().anyMatch(i -> !i.published()) || (annual != null && !annualPublished));
        String fullName = st.getFirstName() + " " + st.getLastName();
        String ref = "TR-" + st.getId() + "-" + c.getId() + "-" + LocalDate.now().toString().replace("-", "");

        PdfBuilder pdf = new PdfBuilder(false, "Relevé de notes - " + fullName + " - généré le " + LocalDate.now().format(DAY) + " - Réf. " + ref,
                provisional ? "PROVISOIRE" : null);
        pdf.title(institution.get());
        pdf.subtitle("RELEVÉ DE NOTES");
        pdf.pair("Étudiant", fullName);
        pdf.pair("Numéro d'étudiant", st.getStudentNumber() == null ? "-" : st.getStudentNumber());
        pdf.pair("Classe", c.getName() + (c.getLevel() == null || c.getLevel().isBlank() ? "" : " (" + c.getLevel() + ")"));
        pdf.pair("Année universitaire", c.getAcademicYear());
        if (provisional) {
            pdf.muted("Document provisoire : certains résultats ne sont pas encore publiés.");
        }
        for (Item it : items) {
            writeSemester(pdf, it, d, scale);
        }
        if (annual != null) {
            pdf.heading("Résultat annuel");
            pdf.pair("Moyenne annuelle", PdfBuilder.num(annual.average(), d) + " / " + PdfBuilder.n(scale) + " - " + PdfBuilder.verdict(annual.status()));
            pdf.pair("Crédits obtenus", annual.creditsObtained() + " / " + annual.creditsTotal());
            if (annual.reason() != null && !annual.reason().isBlank()) {
                pdf.muted(annual.reason());
            }
            if (annual.formula() != null && !annual.formula().isBlank()) {
                pdf.muted(annual.formula());
            }
        }
        String file = "releve-notes-" + slug(st.getStudentNumber() == null ? String.valueOf(st.getId()) : st.getStudentNumber()) + "-" + slug(c.getAcademicYear()) + ".pdf";
        return new Pdf(file, pdf.build());
    }

    private void writeSemester(PdfBuilder pdf, Item it, int d, double scale) {
        SemesterResult r = it.result();
        pdf.heading("Semestre " + it.semester().substring(1) + " - " + it.source());
        for (BasketResult b : r.baskets()) {
            pdf.bold("Panier « " + b.name() + " » - moyenne " + PdfBuilder.num(b.average(), d) + " - " + PdfBuilder.verdict(b.status())
                    + " (seuil " + PdfBuilder.n(b.threshold()) + ")");
            List<List<String>> rows = new ArrayList<>();
            for (SubjectResult s : b.subjects()) {
                rows.add(List.of(s.name(), evaluations(s, d), PdfBuilder.n(s.coefficient()), String.valueOf(s.credits()),
                        s.average() == null ? (s.provisional() == null ? "-" : PdfBuilder.num(s.provisional(), d) + " (prov.)") : PdfBuilder.num(s.average(), d),
                        s.average() == null ? "En attente" : (s.passed() ? "Validée" : "Non validée")));
            }
            pdf.table(new float[]{24, 38, 8, 9, 12, 11}, List.of("Matière", "Évaluations", "Coef.", "Crédits", "Moyenne", "Résultat"), rows);
        }
        pdf.pair("Moyenne du semestre", PdfBuilder.num(r.average(), d) + " / " + PdfBuilder.n(scale) + " - " + PdfBuilder.verdict(r.status()));
        pdf.pair("Crédits obtenus", r.creditsObtained() + " / " + r.creditsTotal());
        if (r.reason() != null && !r.reason().isBlank()) {
            pdf.muted(r.reason());
        }
    }

    private static String evaluations(SubjectResult s, int d) {
        return s.components().stream().map((Component c) -> PdfBuilder.typeLabel(c.type()) + " " + (c.average() == null ? "manquante" : PdfBuilder.num(c.average(), d))
                + " (x" + PdfBuilder.n(c.weight()) + ")").collect(Collectors.joining(" ; "));
    }

    private Item semesterItem(Long studentId, Long classId, String sem, boolean official) {
        ClassResult cr = classResults.findByClassIdAndSemester(classId, sem).orElse(null);
        if (cr == null || "DRAFT".equals(cr.getStatus()) || (official && !"PUBLISHED".equals(cr.getStatus()))) {
            return null;
        }
        StudentResult sr = studentResults.findByClassResultIdAndStudentId(cr.getId(), studentId).orElse(null);
        if (sr == null) {
            return null;
        }
        SemesterResult res = MAPPER.readValue(sr.getDetails(), SemesterResult.class);
        String source = "Session principale";
        boolean published = "PUBLISHED".equals(cr.getStatus());
        for (ExamSession s : sessions.findByClassIdAndSemesterOrderByStartDateDesc(classId, sem)) {
            if (!"RETAKE".equals(s.getType())) {
                continue;
            }
            String st = s.getStatus();
            boolean visible = official ? "PUBLISHED".equals(st)
                    : ("COMPLETED".equals(st) || "PENDING_DELIBERATION".equals(st) || "APPROVED".equals(st) || "PUBLISHED".equals(st));
            if (!visible) {
                continue;
            }
            SessionResult r = sessionResults.findBySessionIdAndStudentId(s.getId(), studentId).orElse(null);
            if (r == null) {
                continue;
            }
            res = MAPPER.readValue(r.getDetails(), SemesterResult.class);
            source = "Après rattrapage";
            published = published && "PUBLISHED".equals(st);
            break;
        }
        return new Item(sem, res, source, published);
    }

    private void add(Map<Long, ClassOption> out, Long classId) {
        if (!out.containsKey(classId)) {
            classRepository.findById(classId).ifPresent(c -> out.put(classId, new ClassOption(c.getId(), c.getName(), c.getAcademicYear())));
        }
    }

    static String slug(String s) {
        String v = s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return v.isEmpty() ? "x" : v;
    }

    private Student student(String email) {
        return userRepository.findByEmail(email).filter(u -> u instanceof Student).map(u -> (Student) u)
                .orElseThrow(() -> new AccessDeniedException("Student account required"));
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }
}