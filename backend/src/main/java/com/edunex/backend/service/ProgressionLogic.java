package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.AnnualResult;

import java.util.Locale;

/** What happens to a student after the annual result: promoted, conditional, repeat or pending. No database: unit tested. */
public final class ProgressionLogic {

    private ProgressionLogic() {
    }

    public record Rules(boolean conditionalEnabled, int maxMissingCredits, double minAnnualAverage) {
    }

    public record Outcome(String decision, String explanation, int missingCredits) {
    }

    public static Outcome decide(AnnualResult annual, Rules rules) {
        if (annual == null || "PENDING".equals(annual.status())) {
            int pendingMissing = annual == null ? 0 : Math.max(0, annual.creditsTotal() - annual.creditsObtained());
            return new Outcome("PENDING", "Résultats annuels incomplets : la décision est en attente.", pendingMissing);
        }
        int missing = Math.max(0, annual.creditsTotal() - annual.creditsObtained());
        Double average = annual.average();
        if ("VALIDATED".equals(annual.status())) {
            return new Outcome("PROMOTED", "Année validée (moyenne annuelle " + fmt(average) + ").", missing);
        }
        boolean enoughAverage = average != null
                && AcademicCalculator.round(average, 2) >= AcademicCalculator.round(rules.minAnnualAverage(), 2);
        if (rules.conditionalEnabled() && enoughAverage && missing <= rules.maxMissingCredits()) {
            return new Outcome("CONDITIONAL", "Passage conditionnel : " + missing + " crédit(s) manquant(s) (maximum " + rules.maxMissingCredits()
                    + "), moyenne annuelle " + fmt(average) + " (minimum " + fmt(rules.minAnnualAverage()) + ").", missing);
        }
        String why = "Année non validée : moyenne annuelle " + fmt(average) + ", " + missing + " crédit(s) manquant(s).";
        if (rules.conditionalEnabled()) {
            why += " Les conditions du passage conditionnel ne sont pas réunies.";
        }
        return new Outcome("REPEAT", why, missing);
    }

    private static String fmt(Double v) {
        return v == null ? "-" : String.format(Locale.ROOT, "%.2f", v);
    }
}