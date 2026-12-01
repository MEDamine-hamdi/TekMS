package com.edunex.backend.service;

import com.edunex.backend.service.AcademicCalculator.SemesterResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

class AnnualOverlayTest {

    private static SemesterResult r(double average) {
        return new SemesterResult(average, average, "VALIDATED", "", List.of(), 0, 0, "");
    }

    @Test
    void aRetakeResultReplacesTheOriginalOneForItsStudentsOnly() {
        SemesterResult a = r(8), b = r(12), a2 = r(11);
        Map<Long, SemesterResult> out = AnnualService.overlay(Map.of(1L, a, 2L, b), List.of(Map.of(1L, a2)));
        assertSame(a2, out.get(1L));
        assertSame(b, out.get(2L));
    }

    @Test
    void theMostRecentSessionWinsWhenSeveralConcernTheSameStudent() {
        SemesterResult a = r(8), newer = r(13), older = r(10);
        Map<Long, SemesterResult> out = AnnualService.overlay(Map.of(1L, a), List.of(Map.of(1L, newer), Map.of(1L, older)));
        assertSame(newer, out.get(1L));
        assertEquals(1, out.size());
    }

    @Test
    void withoutAnySessionTheOriginalResultsStay() {
        SemesterResult a = r(9);
        assertSame(a, AnnualService.overlay(Map.of(1L, a), List.of()).get(1L));
    }
}