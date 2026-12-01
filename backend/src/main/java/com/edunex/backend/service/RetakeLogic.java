package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectResult;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Who must retake what, and which grade counts afterwards. No database: covered by unit tests. */
public final class RetakeLogic {

    private RetakeLogic() {
    }

    public record Candidate(long subjectId, String subjectName, String basketName, Double average, String reason) {
    }

    public static List<Candidate> eligible(SemesterResult res, String mode, Integer max) {
        List<Candidate> out = new ArrayList<>();
        if (res == null || res.baskets() == null) {
            return out;
        }
        String m = mode == null ? "BELOW_THRESHOLD_IN_FAILED_BASKETS" : mode;
        boolean semesterFailed = "NOT_VALIDATED".equals(res.status());
        for (BasketResult b : res.baskets()) {
            boolean failed = "NOT_VALIDATED".equals(b.status());
            for (SubjectResult s : b.subjects()) {
                if (s.average() == null) {
                    continue;
                }
                boolean below = !s.passed();
                boolean pick;
                String reason;
                switch (m) {
                    case "ALL_SUBJECTS_OF_FAILED_BASKETS":
                        pick = failed;
                        reason = "Panier « " + b.name() + " » non validé";
                        break;
                    case "BELOW_THRESHOLD_IF_SEMESTER_FAILED":
                        pick = semesterFailed && below;
                        reason = "Semestre non validé, matière sous le seuil";
                        break;
                    default:
                        pick = failed && below;
                        reason = "Panier « " + b.name() + " » non validé, matière sous le seuil";
                }
                if (pick) {
                    out.add(new Candidate(s.subjectId(), s.name(), b.name(), s.average(), reason));
                }
            }
        }
        out.sort(Comparator.comparingDouble(Candidate::average));
        if (max != null && max > 0 && out.size() > max) {
            return new ArrayList<>(out.subList(0, max));
        }
        return out;
    }

    /** The grade that counts: the cap limits the retake grade, then the policy compares it with the original one. */
    public static double effective(double original, double retake, String policy, Double cap) {
        double r = cap != null ? Math.min(retake, cap) : retake;
        return "KEEP_HIGHEST".equals(policy) ? Math.max(original, r) : r;
    }
}