package com.edunex.backend.service;

import com.edunex.backend.dto.AcademicDto;
import com.edunex.backend.entity.AcademicRules;
import com.edunex.backend.entity.Basket;
import com.edunex.backend.entity.BasketSubject;
import com.edunex.backend.entity.SchoolClass;
import com.edunex.backend.entity.Subject;
import com.edunex.backend.exception.BadRequestException;
import com.edunex.backend.exception.ConflictException;
import com.edunex.backend.exception.ResourceNotFoundException;
import com.edunex.backend.repository.BasketRepository;
import com.edunex.backend.repository.BasketSubjectRepository;
import com.edunex.backend.repository.SchoolClassRepository;
import com.edunex.backend.repository.SubjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Baskets (paniers): groups of subjects of a class in a semester, with coefficients, credits and a validation threshold. */
@Service
@RequiredArgsConstructor
public class BasketService {

    private static final Set<String> SEMESTERS = Set.of("S1", "S2");

    private final BasketRepository baskets;
    private final BasketSubjectRepository basketSubjects;
    private final SchoolClassRepository classRepository;
    private final SubjectRepository subjectRepository;
    private final AcademicRulesService rulesService;
    // @lock-field

    @Transactional(readOnly = true)
    public List<AcademicDto.ClassOption> classOptions() {
        return classRepository.findAll().stream().sorted(Comparator.comparing(SchoolClass::getAcademicYear).reversed().thenComparing(SchoolClass::getName))
                .map(c -> new AcademicDto.ClassOption(c.getId(), c.getName(), c.getLevel(), c.getAcademicYear(),
                        c.getSubjects().stream().sorted(Comparator.comparing(Subject::getName))
                                .map(s -> new AcademicDto.SubjectOption(s.getId(), s.getName(), s.getCode())).toList()))
                .toList();
    }

    @Transactional
    public List<AcademicDto.BasketView> list(Long classId) {
        SchoolClass c = schoolClass(classId);
        AcademicRules rules = rulesService.get();
        return baskets.findByClassIdOrderBySemesterAscNameAsc(classId).stream().map(b -> view(b, c, rules)).toList();
    }

    @Transactional
    public AcademicDto.BasketView create(AcademicDto.BasketSave req) {
        SchoolClass c = schoolClass(req.classId());
        String semester = semester(req.semester());
        lock(c.getId(), semester);
        AcademicRules rules = rulesService.get();
        checkName(null, c.getId(), semester, req.name());
        checkThreshold(req.thresholdOverride(), rules);
        Basket b = new Basket();
        apply(b, req, semester);
        b = baskets.save(b);
        saveSubjects(b, c, req.subjects(), rules);
        return view(b, c, rules);
    }

    @Transactional
    public AcademicDto.BasketView update(Long id, AcademicDto.BasketSave req) {
        Basket b = basket(id);
        if (!b.getClassId().equals(req.classId())) {
            throw new BadRequestException("The class of a basket cannot change");
        }
        SchoolClass c = schoolClass(b.getClassId());
        String semester = semester(req.semester());
        lock(c.getId(), b.getSemester());
        lock(c.getId(), semester);
        AcademicRules rules = rulesService.get();
        checkName(id, c.getId(), semester, req.name());
        checkThreshold(req.thresholdOverride(), rules);
        apply(b, req, semester);
        saveSubjects(b, c, req.subjects(), rules);
        return view(b, c, rules);
    }

    @Transactional
    public void delete(Long id) {
        Basket b = basket(id);
        lock(b.getClassId(), b.getSemester());
        basketSubjects.deleteAll(basketSubjects.findByBasketId(id));
        baskets.delete(b);
    }

    // ---------- helpers ----------

    private void lock(Long classId, String semester) {
        // @lock-body
    }

    private void apply(Basket b, AcademicDto.BasketSave req, String semester) {
        b.setName(req.name().trim());
        b.setDescription(req.description() == null || req.description().isBlank() ? null : req.description().trim());
        b.setClassId(req.classId());
        b.setSemester(semester);
        b.setThresholdOverride(req.thresholdOverride());
    }

    private void checkName(Long selfId, Long classId, String semester, String name) {
        boolean clash = baskets.findByClassIdAndSemester(classId, semester).stream()
                .anyMatch(o -> !o.getId().equals(selfId) && o.getName().equalsIgnoreCase(name.trim()));
        if (clash) {
            throw new ConflictException("A basket with this name already exists in this class and semester");
        }
    }

    private static void checkThreshold(Double override, AcademicRules rules) {
        if (override != null && (override < 0 || override > rules.getGradingScale())) {
            throw new BadRequestException("The threshold must be between 0 and the grading scale");
        }
    }

    private void saveSubjects(Basket b, SchoolClass c, List<AcademicDto.BasketSubjectInput> input, AcademicRules rules) {
        Set<Long> classSubjects = c.getSubjects().stream().map(Subject::getId).collect(Collectors.toSet());
        Set<Long> seen = new HashSet<>();
        for (AcademicDto.BasketSubjectInput in : input) {
            if (!seen.add(in.subjectId())) {
                throw new BadRequestException("A subject appears twice in this basket");
            }
            if (!classSubjects.contains(in.subjectId())) {
                throw new BadRequestException("A subject does not belong to this class");
            }
        }
        if (!rules.isAllowSubjectInSeveralBaskets()) {
            for (Basket other : baskets.findByClassIdOrderBySemesterAscNameAsc(c.getId())) {
                if (other.getId().equals(b.getId())) {
                    continue;
                }
                for (BasketSubject bs : basketSubjects.findByBasketId(other.getId())) {
                    if (seen.contains(bs.getSubjectId())) {
                        throw new ConflictException("A subject is already in the basket « " + other.getName() + " » (" + other.getSemester() + ")");
                    }
                }
            }
        }
        Map<Long, BasketSubject> existing = basketSubjects.findByBasketId(b.getId()).stream()
                .collect(Collectors.toMap(BasketSubject::getSubjectId, x -> x));
        basketSubjects.deleteAll(existing.values().stream().filter(x -> !seen.contains(x.getSubjectId())).toList());
        for (AcademicDto.BasketSubjectInput in : input) {
            BasketSubject x = existing.getOrDefault(in.subjectId(), new BasketSubject());
            x.setBasketId(b.getId());
            x.setSubjectId(in.subjectId());
            x.setCoefficient(in.coefficient());
            x.setCredits(in.credits());
            basketSubjects.save(x);
        }
    }

    private AcademicDto.BasketView view(Basket b, SchoolClass c, AcademicRules rules) {
        List<BasketSubject> list = basketSubjects.findByBasketId(b.getId());
        Map<Long, Subject> names = subjectRepository.findAllById(list.stream().map(BasketSubject::getSubjectId).toList()).stream()
                .collect(Collectors.toMap(Subject::getId, s -> s));
        List<AcademicDto.BasketSubjectView> subs = list.stream().filter(x -> names.containsKey(x.getSubjectId()))
                .sorted(Comparator.comparing((BasketSubject x) -> names.get(x.getSubjectId()).getName()))
                .map(x -> new AcademicDto.BasketSubjectView(x.getSubjectId(), names.get(x.getSubjectId()).getName(),
                        names.get(x.getSubjectId()).getCode(), x.getCoefficient(), x.getCredits())).toList();
        return new AcademicDto.BasketView(b.getId(), b.getName(), b.getDescription(), c.getId(), c.getName(), c.getLevel(), c.getAcademicYear(),
                b.getSemester(), b.getThresholdOverride(), b.getThresholdOverride() != null ? b.getThresholdOverride() : rules.getBasketThreshold(),
                subs.stream().mapToDouble(AcademicDto.BasketSubjectView::coefficient).sum(),
                subs.stream().mapToInt(AcademicDto.BasketSubjectView::credits).sum(), subs);
    }

    private static String semester(String s) {
        String v = s == null ? "" : s.trim().toUpperCase();
        if (!SEMESTERS.contains(v)) {
            throw new BadRequestException("The semester is S1 or S2");
        }
        return v;
    }

    private SchoolClass schoolClass(Long id) {
        return classRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Class not found"));
    }

    private Basket basket(Long id) {
        return baskets.findById(id).orElseThrow(() -> new ResourceNotFoundException("Basket not found"));
    }
}