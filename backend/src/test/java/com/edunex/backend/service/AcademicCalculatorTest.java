package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.AnnualResult;
import com.edunex.backend.service.AcademicCalculator.BasketIn;
import com.edunex.backend.service.AcademicCalculator.BasketResult;
import com.edunex.backend.service.AcademicCalculator.GradeIn;
import com.edunex.backend.service.AcademicCalculator.Rules;
import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import com.edunex.backend.service.AcademicCalculator.SubjectIn;
import com.edunex.backend.service.AcademicCalculator.SubjectResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class AcademicCalculatorTest {

    private static final double EPS = 1e-9;

    private static Rules rules() {
        return new Rules(20, 8, 10, 10, 10, "COEFFICIENT", "EQUAL", 1, 1, true, null, true, "BASKET_VALIDATED", "PENDING", 2);
    }

    private static Rules with(String semesterMethod, String annualMethod, double w1, double w2, boolean compBaskets, Double floor,
                              boolean compSemesters, String creditRule, String missing, int decimals) {
        return new Rules(20, 8, 10, 10, 10, semesterMethod, annualMethod, w1, w2, compBaskets, floor, compSemesters, creditRule, missing, decimals);
    }

    private static SubjectIn subject(long id, double coef, int credits, Map<String, Double> weights, GradeIn... grades) {
        return new SubjectIn(id, "S" + id, "C" + id, coef, credits, weights, List.of(grades));
    }

    private static SubjectIn simple(long id, double coef, int credits, double average) {
        return subject(id, coef, credits, Map.of("EXAM", 1.0), new GradeIn("EXAM", average));
    }

    // ---------- subject ----------

    @Test
    void subjectAverageIsTheWeightedAverageOfTheComponents() {
        SubjectResult r = AcademicCalculator.subject(subject(1, 1, 0, Map.of("EXAM", 60.0, "ASSIGNMENT", 40.0),
                new GradeIn("EXAM", 14), new GradeIn("EXAM", 16), new GradeIn("ASSIGNMENT", 10)), rules());
        assertEquals(13.0, r.average(), EPS);
        assertEquals("COMPLETE", r.status());
    }

    @Test
    void aMissingComponentKeepsTheSubjectPendingOrCountsAsZeroAccordingToTheRule() {
        SubjectIn s = subject(1, 1, 0, Map.of("EXAM", 60.0, "PRACTICAL", 40.0), new GradeIn("EXAM", 12));
        SubjectResult pending = AcademicCalculator.subject(s, rules());
        assertNull(pending.average());
        assertEquals("PENDING", pending.status());
        assertEquals(12.0, pending.provisional(), EPS);
        SubjectResult zero = AcademicCalculator.subject(s, with("COEFFICIENT", "EQUAL", 1, 1, true, null, true, "BASKET_VALIDATED", "ZERO", 2));
        assertEquals(7.2, zero.average(), EPS);
    }

    @Test
    void withoutConfiguredWeightsTheTypesPresentCountEqually() {
        SubjectResult r = AcademicCalculator.subject(subject(1, 1, 0, Map.of(), new GradeIn("EXAM", 10), new GradeIn("QUIZ", 14)), rules());
        assertEquals(12.0, r.average(), EPS);
    }

    @Test
    void aSubjectWithoutGradesIsPending() {
        SubjectResult r = AcademicCalculator.subject(subject(1, 1, 0, Map.of("EXAM", 1.0)), rules());
        assertNull(r.average());
        assertEquals("PENDING", r.status());
    }

    // ---------- basket ----------

    @Test
    void basketAverageUsesTheCoefficients() {
        BasketResult b = AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(simple(1, 2, 4, 10), simple(2, 1, 2, 16))), rules());
        assertEquals(12.0, b.average(), EPS);
        assertEquals("VALIDATED", b.status());
        assertEquals(6, b.creditsObtained());
    }

    @Test
    void aFailedBasketOnlyListsTheSubjectsBelowTheSubjectThreshold() {
        BasketResult b = AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(simple(1, 3, 0, 4), simple(2, 1, 0, 12))), rules());
        assertEquals(6.0, b.average(), EPS);
        assertEquals("NOT_VALIDATED", b.status());
        assertEquals(List.of(1L), b.retakeSubjectIds());
        assertEquals(0, b.creditsObtained());
    }

    @Test
    void theBasketThresholdIsInclusive() {
        BasketResult b = AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(simple(1, 1, 0, 8))), rules());
        assertEquals("VALIDATED", b.status());
    }

    @Test
    void comparisonsUseTheConfiguredNumberOfDecimals() {
        SubjectIn s = simple(1, 1, 0, 7.995);
        assertEquals("VALIDATED", AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(s)), rules()).status());
        Rules three = with("COEFFICIENT", "EQUAL", 1, 1, true, null, true, "BASKET_VALIDATED", "PENDING", 3);
        assertEquals("NOT_VALIDATED", AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(s)), three).status());
    }

    @Test
    void aBasketWithAPendingSubjectIsPending() {
        SubjectIn empty = subject(2, 1, 0, Map.of("EXAM", 1.0));
        BasketResult b = AcademicCalculator.basket(new BasketIn(1, "B", 8, List.of(simple(1, 1, 0, 14), empty)), rules());
        assertEquals("PENDING", b.status());
        assertNull(b.average());
        assertEquals(14.0, b.provisional(), EPS);
    }

    // ---------- semester ----------

    private static List<BasketIn> twoBaskets(double a, double b) {
        return List.of(new BasketIn(1, "A", 8, List.of(simple(1, 1, 6, a))), new BasketIn(2, "B", 8, List.of(simple(2, 1, 6, b))));
    }

    @Test
    void aGoodBasketCompensatesAWeakOneWhenCompensationIsAllowed() {
        SemesterResult s = AcademicCalculator.semester(twoBaskets(6, 16), rules());
        assertEquals(11.0, s.average(), EPS);
        assertEquals("VALIDATED", s.status());
        assertEquals(12, s.creditsObtained());
    }

    @Test
    void withoutCompensationEveryBasketMustBeValidated() {
        Rules r = with("COEFFICIENT", "EQUAL", 1, 1, false, null, true, "BASKET_VALIDATED", "PENDING", 2);
        assertEquals("NOT_VALIDATED", AcademicCalculator.semester(twoBaskets(6, 16), r).status());
        assertEquals("VALIDATED", AcademicCalculator.semester(twoBaskets(9, 16), r).status());
    }

    @Test
    void aBasketBelowTheFloorCannotBeCompensated() {
        Rules r = with("COEFFICIENT", "EQUAL", 1, 1, true, 7.0, true, "BASKET_VALIDATED", "PENDING", 2);
        SemesterResult s = AcademicCalculator.semester(twoBaskets(6, 16), r);
        assertEquals("NOT_VALIDATED", s.status());
        assertNotNull(s.reason());
    }

    @Test
    void theSemesterAverageCanBeCalculatedByCoefficientsOrByCredits() {
        List<BasketIn> input = List.of(new BasketIn(1, "A", 8, List.of(simple(1, 1, 6, 10), simple(2, 1, 2, 16))));
        assertEquals(13.0, AcademicCalculator.semester(input, rules()).average(), EPS);
        Rules credit = with("CREDIT", "EQUAL", 1, 1, true, null, true, "BASKET_VALIDATED", "PENDING", 2);
        assertEquals(11.5, AcademicCalculator.semester(input, credit).average(), EPS);
    }

    @Test
    void aSemesterWithoutBasketsIsPending() {
        assertEquals("PENDING", AcademicCalculator.semester(List.of(), rules()).status());
    }

    // ---------- year ----------

    private static SemesterResult sem(double average, int credits, String status) {
        return new SemesterResult(average, average, status, "", List.of(), credits, credits, "");
    }

    @Test
    void theAnnualAverageIsEqualCreditWeightedOrCustom() {
        SemesterResult s1 = sem(12, 30, "VALIDATED");
        SemesterResult s2 = sem(14, 20, "VALIDATED");
        assertEquals(13.0, AcademicCalculator.annual(s1, s2, rules()).average(), EPS);
        Rules credit = with("COEFFICIENT", "CREDIT", 1, 1, true, null, true, "BASKET_VALIDATED", "PENDING", 2);
        assertEquals(12.8, AcademicCalculator.annual(s1, s2, credit).average(), EPS);
        Rules custom = with("COEFFICIENT", "CUSTOM", 1, 2, true, null, true, "BASKET_VALIDATED", "PENDING", 2);
        assertEquals(40.0 / 3, AcademicCalculator.annual(s1, s2, custom).average(), EPS);
    }

    @Test
    void theYearIsPendingWhileASemesterIsMissingOrPending() {
        assertEquals("PENDING", AcademicCalculator.annual(sem(12, 30, "VALIDATED"), null, rules()).status());
        SemesterResult pending = new SemesterResult(null, 11.0, "PENDING", "", List.of(), 30, 0, "");
        AnnualResult y = AcademicCalculator.annual(sem(12, 30, "VALIDATED"), pending, rules());
        assertEquals("PENDING", y.status());
        assertNull(y.average());
    }

    @Test
    void theYearIsValidatedByCompensationOnlyWhenAllowed() {
        SemesterResult s1 = sem(8, 30, "NOT_VALIDATED");
        SemesterResult s2 = sem(14, 30, "VALIDATED");
        assertEquals("VALIDATED", AcademicCalculator.annual(s1, s2, rules()).status());
        Rules strict = with("COEFFICIENT", "EQUAL", 1, 1, true, null, false, "BASKET_VALIDATED", "PENDING", 2);
        assertEquals("NOT_VALIDATED", AcademicCalculator.annual(s1, s2, strict).status());
    }
}