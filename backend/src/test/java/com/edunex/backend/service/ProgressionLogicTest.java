package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionLogicTest {

    private static final ProgressionLogic.Rules OFF = new ProgressionLogic.Rules(false, 0, 0);
    private static final ProgressionLogic.Rules ON = new ProgressionLogic.Rules(true, 6, 8);

    private static AnnualResult annual(Double average, String status, int obtained, int total) {
        return new AnnualResult(average, average, status, "", total, obtained, "");
    }

    @Test
    void aValidatedYearIsPromoted() {
        ProgressionLogic.Outcome o = ProgressionLogic.decide(annual(12.0, "VALIDATED", 60, 60), OFF);
        assertEquals("PROMOTED", o.decision());
        assertEquals(0, o.missingCredits());
    }

    @Test
    void anIncompleteYearStaysPending() {
        assertEquals("PENDING", ProgressionLogic.decide(null, ON).decision());
        assertEquals("PENDING", ProgressionLogic.decide(annual(null, "PENDING", 0, 60), ON).decision());
    }

    @Test
    void withoutConditionalProgressionAFailedYearIsRepeated() {
        ProgressionLogic.Outcome o = ProgressionLogic.decide(annual(9.0, "NOT_VALIDATED", 54, 60), OFF);
        assertEquals("REPEAT", o.decision());
        assertEquals(6, o.missingCredits());
    }

    @Test
    void conditionalProgressionNeedsFewEnoughMissingCreditsAndAnAverageHighEnough() {
        assertEquals("CONDITIONAL", ProgressionLogic.decide(annual(9.0, "NOT_VALIDATED", 54, 60), ON).decision());
        assertEquals("REPEAT", ProgressionLogic.decide(annual(9.0, "NOT_VALIDATED", 53, 60), ON).decision());
        assertEquals("REPEAT", ProgressionLogic.decide(annual(7.99, "NOT_VALIDATED", 60, 60), ON).decision());
    }

    @Test
    void theBoundariesAreInclusive() {
        assertEquals("CONDITIONAL", ProgressionLogic.decide(annual(8.0, "NOT_VALIDATED", 54, 60), ON).decision());
        assertEquals("CONDITIONAL", ProgressionLogic.decide(annual(7.996, "NOT_VALIDATED", 54, 60), ON).decision());
    }

    @Test
    void theExplanationSaysWhy() {
        String why = ProgressionLogic.decide(annual(7.0, "NOT_VALIDATED", 50, 60), ON).explanation();
        assertTrue(why.contains("7.00"));
        assertTrue(why.contains("10 crédit(s)"));
        assertTrue(why.contains("conditions du passage conditionnel"));
    }
}