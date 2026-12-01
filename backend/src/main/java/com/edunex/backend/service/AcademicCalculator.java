package com.edunex.backend.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The academic formulas, with every step written out. No database here: it is fully covered by unit tests. */
public final class AcademicCalculator {

    private AcademicCalculator() {
    }

    public record Rules(double scale, double basketThreshold, double subjectThreshold, double semesterThreshold, double annualThreshold,
                        String semesterMethod, String annualMethod, double annualWeightS1, double annualWeightS2,
                        boolean compensationBetweenBaskets, Double basketFloor, boolean compensationBetweenSemesters,
                        String creditRule, String missingGradePolicy, int decimals) {
    }

    public record GradeIn(String type, double value) {
    }

    public record SubjectIn(long subjectId, String name, String code, double coefficient, int credits, Map<String, Double> weights,
                            List<GradeIn> grades) {
    }

    public record BasketIn(long id, String name, double threshold, List<SubjectIn> subjects) {
    }

    public record Component(String type, double weight, Double average, int count, boolean missing) {
    }

    public record SubjectResult(long subjectId, String name, String code, double coefficient, int credits, List<Component> components,
                                Double average, Double provisional, String status, boolean passed, String formula) {
    }

    public record BasketResult(long id, String name, double threshold, List<SubjectResult> subjects, Double average, Double provisional,
                               String status, double coefficientSum, int credits, int creditsObtained, List<Long> retakeSubjectIds,
                               String formula) {
    }

    public record SemesterResult(Double average, Double provisional, String status, String reason, List<BasketResult> baskets,
                                 int creditsTotal, int creditsObtained, String formula) {
    }

    public record AnnualResult(Double average, Double provisional, String status, String reason, int creditsTotal, int creditsObtained,
                               String formula) {
    }

    // ---------- helpers ----------

    static double round(double v, int decimals) {
        return BigDecimal.valueOf(v).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
    }

    private static String f(double v, int d) {
        return String.format(Locale.ROOT, "%." + d + "f", v);
    }

    private static String n(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }

    private static boolean reaches(double value, double threshold, int d) {
        return round(value, d) >= round(threshold, d);
    }

    // ---------- subject ----------

    public static SubjectResult subject(SubjectIn s, Rules r) {
        int d = r.decimals();
        Map<String, Double> weights = new LinkedHashMap<>();
        s.weights().forEach((k, v) -> {
            if (v != null && v > 0) {
                weights.put(k, v);
            }
        });
        if (weights.isEmpty()) {
            for (GradeIn g : s.grades()) {
                weights.putIfAbsent(g.type(), 1.0);
            }
        }
        List<Component> components = new ArrayList<>();
        List<String> parts = new ArrayList<>();
        double sum = 0;
        double weightAll = 0;
        double weightPresent = 0;
        boolean missing = false;
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            double w = e.getValue();
            List<Double> values = new ArrayList<>();
            for (GradeIn g : s.grades()) {
                if (g.type().equals(e.getKey())) {
                    values.add(g.value());
                }
            }
            weightAll += w;
            if (values.isEmpty()) {
                components.add(new Component(e.getKey(), w, null, 0, true));
                missing = true;
                continue;
            }
            double avg = values.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            components.add(new Component(e.getKey(), w, avg, values.size(), false));
            sum += avg * w;
            weightPresent += w;
            parts.add(f(avg, d) + " × " + n(w));
        }
        boolean none = s.grades().isEmpty() || weightPresent == 0;
        Double provisional = none ? null : sum / weightPresent;
        boolean zero = "ZERO".equals(r.missingGradePolicy());
        Double average = null;
        String status = "PENDING";
        String formula;
        if (none) {
            formula = "Aucune note pour cette matière.";
        } else if (missing && !zero) {
            formula = "Évaluation manquante : la matière est en attente. Moyenne provisoire = (" + String.join(" + ", parts) + ") / " + n(weightPresent)
                    + " = " + f(provisional, d);
        } else {
            average = sum / weightAll;
            status = "COMPLETE";
            formula = "(" + String.join(" + ", parts) + ") / " + n(weightAll) + " = " + f(average, d)
                    + (missing ? " (l'évaluation manquante compte pour 0)" : "");
        }
        boolean passed = average != null && reaches(average, r.subjectThreshold(), d);
        return new SubjectResult(s.subjectId(), s.name(), s.code(), s.coefficient(), s.credits(), components, average, provisional, status, passed, formula);
    }

    // ---------- basket ----------

    public static BasketResult basket(BasketIn b, Rules r) {
        int d = r.decimals();
        List<SubjectResult> subs = new ArrayList<>();
        for (SubjectIn s : b.subjects()) {
            subs.add(subject(s, r));
        }
        double coefSum = subs.stream().mapToDouble(SubjectResult::coefficient).sum();
        int credits = subs.stream().mapToInt(SubjectResult::credits).sum();
        double num = 0;
        double den = 0;
        List<String> parts = new ArrayList<>();
        boolean pending = subs.isEmpty();
        for (SubjectResult s : subs) {
            if (s.average() == null) {
                pending = true;
                continue;
            }
            num += s.average() * s.coefficient();
            den += s.coefficient();
            parts.add(f(s.average(), d) + " × " + n(s.coefficient()));
        }
        Double provisional = den > 0 ? num / den : null;
        Double average = pending ? null : provisional;
        String status;
        String formula;
        if (average == null) {
            status = "PENDING";
            formula = provisional == null ? "En attente des notes." : "En attente d'une matière. Moyenne provisoire = (" + String.join(" + ", parts) + ") / " + n(den) + " = " + f(provisional, d);
        } else {
            status = reaches(average, b.threshold(), d) ? "VALIDATED" : "NOT_VALIDATED";
            formula = "(" + String.join(" + ", parts) + ") / " + n(den) + " = " + f(average, d) + " (seuil de validation : " + n(b.threshold()) + ")";
        }
        int obtained = 0;
        if ("BASKET_VALIDATED".equals(r.creditRule())) {
            obtained = "VALIDATED".equals(status) ? credits : 0;
        } else if ("SUBJECT_THRESHOLD".equals(r.creditRule())) {
            obtained = subs.stream().filter(SubjectResult::passed).mapToInt(SubjectResult::credits).sum();
        }
        List<Long> retake = new ArrayList<>();
        if ("NOT_VALIDATED".equals(status)) {
            for (SubjectResult s : subs) {
                if (s.average() != null && !s.passed()) {
                    retake.add(s.subjectId());
                }
            }
        }
        return new BasketResult(b.id(), b.name(), b.threshold(), subs, average, provisional, status, coefSum, credits, obtained, retake, formula);
    }

    // ---------- semester ----------

    public static SemesterResult semester(List<BasketIn> input, Rules r) {
        int d = r.decimals();
        List<BasketResult> baskets = new ArrayList<>();
        for (BasketIn b : input) {
            baskets.add(basket(b, r));
        }
        if (baskets.isEmpty()) {
            return new SemesterResult(null, null, "PENDING", "Aucun panier n'est défini pour ce semestre.", baskets, 0, 0, "");
        }
        List<SubjectResult> all = new ArrayList<>();
        baskets.forEach(b -> all.addAll(b.subjects()));
        int creditsTotal = baskets.stream().mapToInt(BasketResult::credits).sum();
        boolean byCredit = "CREDIT".equals(r.semesterMethod()) && creditsTotal > 0;
        double num = 0;
        double den = 0;
        List<String> parts = new ArrayList<>();
        boolean pending = all.isEmpty();
        for (SubjectResult s : all) {
            if (s.average() == null) {
                pending = true;
                continue;
            }
            double weight = byCredit ? s.credits() : s.coefficient();
            num += s.average() * weight;
            den += weight;
            parts.add(f(s.average(), d) + " × " + n(weight));
        }
        Double provisional = den > 0 ? num / den : null;
        String unit = byCredit ? "crédits" : "coefficients";
        String basis = "(" + String.join(" + ", parts) + ") / " + n(den);
        int partial = "SEMESTER_VALIDATED".equals(r.creditRule()) ? 0 : baskets.stream().mapToInt(BasketResult::creditsObtained).sum();
        if (pending || provisional == null) {
            String formula = provisional == null ? "En attente des notes." : "En attente de notes. Moyenne provisoire (" + unit + ") = " + basis + " = " + f(provisional, d);
            return new SemesterResult(null, provisional, "PENDING", "Certaines matières n'ont pas toutes leurs notes.", baskets, creditsTotal, partial, formula);
        }
        double average = provisional;
        boolean averageOk = reaches(average, r.semesterThreshold(), d);
        boolean allValidated = baskets.stream().allMatch(b -> "VALIDATED".equals(b.status()));
        boolean floorOk = true;
        String failed = null;
        if (r.basketFloor() != null) {
            for (BasketResult b : baskets) {
                if (b.average() != null && !reaches(b.average(), r.basketFloor(), d)) {
                    floorOk = false;
                    failed = b.name();
                    break;
                }
            }
        }
        String reason;
        boolean validated;
        if (!averageOk) {
            validated = false;
            reason = "La moyenne du semestre (" + f(average, d) + ") est inférieure au seuil de " + n(r.semesterThreshold()) + ".";
        } else if (!floorOk) {
            validated = false;
            reason = "Le panier « " + failed + " » est sous la moyenne plancher de " + n(r.basketFloor()) + " : pas de compensation possible.";
        } else if (!r.compensationBetweenBaskets() && !allValidated) {
            validated = false;
            reason = "La compensation entre paniers n'est pas autorisée et un panier n'est pas validé.";
        } else {
            validated = true;
            reason = allValidated ? "Tous les paniers sont validés." : "Semestre validé par compensation entre les paniers.";
        }
        int obtained;
        if ("SUBJECT_THRESHOLD".equals(r.creditRule())) {
            obtained = baskets.stream().mapToInt(BasketResult::creditsObtained).sum();
        } else {
            obtained = validated && (r.compensationBetweenBaskets() || "SEMESTER_VALIDATED".equals(r.creditRule())) ? creditsTotal
                    : "SEMESTER_VALIDATED".equals(r.creditRule()) ? 0 : baskets.stream().mapToInt(BasketResult::creditsObtained).sum();
        }
        String formula = "Moyenne du semestre (" + unit + ") = " + basis + " = " + f(average, d) + " (seuil : " + n(r.semesterThreshold()) + ")";
        return new SemesterResult(average, average, validated ? "VALIDATED" : "NOT_VALIDATED", reason, baskets, creditsTotal, obtained, formula);
    }

    // ---------- year ----------

    public static AnnualResult annual(SemesterResult s1, SemesterResult s2, Rules r) {
        int d = r.decimals();
        if (s1 == null || s2 == null) {
            return new AnnualResult(null, null, "PENDING", "Les deux semestres sont nécessaires.", 0, 0, "");
        }
        int creditsTotal = s1.creditsTotal() + s2.creditsTotal();
        Double a1 = s1.average();
        Double a2 = s2.average();
        double w1;
        double w2;
        String method;
        switch (r.annualMethod() == null ? "EQUAL" : r.annualMethod()) {
            case "CREDIT":
                w1 = s1.creditsTotal();
                w2 = s2.creditsTotal();
                method = "pondérée par les crédits";
                if (w1 + w2 == 0) {
                    w1 = 1;
                    w2 = 1;
                    method = "égale (aucun crédit défini)";
                }
                break;
            case "CUSTOM":
                w1 = r.annualWeightS1();
                w2 = r.annualWeightS2();
                method = "pondération personnalisée";
                break;
            default:
                w1 = 1;
                w2 = 1;
                method = "égale";
        }
        if (a1 == null || a2 == null) {
            Double provisional = a1 != null ? a1 : a2;
            return new AnnualResult(null, provisional, "PENDING", "Un semestre est encore en attente.", creditsTotal, s1.creditsObtained() + s2.creditsObtained(),
                    provisional == null ? "" : "Moyenne provisoire : " + f(provisional, d));
        }
        double average = (a1 * w1 + a2 * w2) / (w1 + w2);
        boolean averageOk = reaches(average, r.annualThreshold(), d);
        boolean bothValidated = "VALIDATED".equals(s1.status()) && "VALIDATED".equals(s2.status());
        boolean validated = averageOk && (r.compensationBetweenSemesters() || bothValidated);
        String reason = !averageOk ? "La moyenne annuelle est inférieure au seuil de " + n(r.annualThreshold()) + "."
                : validated ? (bothValidated ? "Les deux semestres sont validés." : "Année validée par compensation entre les semestres.")
                : "La compensation entre semestres n'est pas autorisée et un semestre n'est pas validé.";
        int obtained = s1.creditsObtained() + s2.creditsObtained();
        if (validated && r.compensationBetweenSemesters()) {
            obtained = creditsTotal;
        }
        String formula = "Moyenne annuelle (" + method + ") = (" + f(a1, d) + " × " + n(w1) + " + " + f(a2, d) + " × " + n(w2) + ") / " + n(w1 + w2)
                + " = " + f(average, d) + " (seuil : " + n(r.annualThreshold()) + ")";
        return new AnnualResult(average, average, validated ? "VALIDATED" : "NOT_VALIDATED", reason, creditsTotal, obtained, formula);
    }
}