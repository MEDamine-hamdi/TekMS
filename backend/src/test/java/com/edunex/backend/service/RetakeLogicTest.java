package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetakeLogicTest {

    private static SubjectResult sub(long id, Double avg, boolean passed) {
        return new SubjectResult(id, "S" + id, "C" + id, 1, 0, List.of(), avg, avg, avg == null ? "PENDING" : "COMPLETE", passed, "");
    }

    private static BasketResult basket(long id, String status, SubjectResult... subs) {
        return new BasketResult(id, "B" + id, 8, List.of(subs), null, null, status, 0, 0, 0, List.of(), "");
    }

    private static SemesterResult semester(String status, BasketResult... baskets) {
        return new SemesterResult(null, null, status, "", List.of(baskets), 0, 0, "");
    }

    @Test
    void byDefaultOnlySubjectsBelowTheThresholdInAFailedBasketAreListed() {
        SemesterResult r = semester("VALIDATED", basket(1, "NOT_VALIDATED", sub(1, 4.0, false), sub(2, 12.0, true)), basket(2, "VALIDATED", sub(3, 5.0, false)));
        List<RetakeLogic.Candidate> c = RetakeLogic.eligible(r, "BELOW_THRESHOLD_IN_FAILED_BASKETS", null);
        assertEquals(1, c.size());
        assertEquals(1L, c.get(0).subjectId());
    }

    @Test
    void aValidatedBasketNeverGeneratesARetake() {
        SemesterResult r = semester("VALIDATED", basket(1, "VALIDATED", sub(1, 4.0, false)));
        assertTrue(RetakeLogic.eligible(r, null, null).isEmpty());
    }

    @Test
    void theAllSubjectsRuleListsEverySubjectOfAFailedBasket() {
        SemesterResult r = semester("NOT_VALIDATED", basket(1, "NOT_VALIDATED", sub(1, 4.0, false), sub(2, 12.0, true)));
        assertEquals(2, RetakeLogic.eligible(r, "ALL_SUBJECTS_OF_FAILED_BASKETS", null).size());
    }

    @Test
    void theSemesterRuleNeedsAFailedSemester() {
        BasketResult b = basket(1, "VALIDATED", sub(1, 6.0, false), sub(2, 12.0, true));
        assertTrue(RetakeLogic.eligible(semester("VALIDATED", b), "BELOW_THRESHOLD_IF_SEMESTER_FAILED", null).isEmpty());
        assertEquals(1, RetakeLogic.eligible(semester("NOT_VALIDATED", b), "BELOW_THRESHOLD_IF_SEMESTER_FAILED", null).size());
    }

    @Test
    void aPendingSubjectIsNeverListed() {
        SemesterResult r = semester("PENDING", basket(1, "NOT_VALIDATED", sub(1, null, false)));
        assertTrue(RetakeLogic.eligible(r, "ALL_SUBJECTS_OF_FAILED_BASKETS", null).isEmpty());
    }

    @Test
    void theMaximumKeepsTheWeakestSubjects() {
        SemesterResult r = semester("NOT_VALIDATED", basket(1, "NOT_VALIDATED", sub(1, 7.0, false), sub(2, 3.0, false), sub(3, 5.0, false)));
        List<RetakeLogic.Candidate> c = RetakeLogic.eligible(r, null, 2);
        assertEquals(List.of(2L, 3L), c.stream().map(RetakeLogic.Candidate::subjectId).toList());
    }

    @Test
    void theRetakePolicyReplacesOrKeepsTheHighestAndAppliesTheCap() {
        assertEquals(6.0, RetakeLogic.effective(12.0, 6.0, "REPLACE", null), 1e-9);
        assertEquals(12.0, RetakeLogic.effective(12.0, 6.0, "KEEP_HIGHEST", null), 1e-9);
        assertEquals(14.0, RetakeLogic.effective(12.0, 14.0, "KEEP_HIGHEST", null), 1e-9);
        assertEquals(10.0, RetakeLogic.effective(4.0, 16.0, "REPLACE", 10.0), 1e-9);
        assertEquals(10.0, RetakeLogic.effective(4.0, 16.0, "KEEP_HIGHEST", 10.0), 1e-9);
        assertEquals(12.0, RetakeLogic.effective(12.0, 16.0, "KEEP_HIGHEST", 10.0), 1e-9);
    }
}