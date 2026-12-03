package com.edunex.backend.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ComplaintFlowTest {

    private static final LocalDateTime PUBLISHED = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Test
    void theComplaintPeriodStartsAtThePublication() {
        assertTrue(ComplaintFlow.windowOpen(PUBLISHED, 7, PUBLISHED));
        assertTrue(ComplaintFlow.windowOpen(PUBLISHED, 7, PUBLISHED.plusDays(7)));
        assertFalse(ComplaintFlow.windowOpen(PUBLISHED, 7, PUBLISHED.plusDays(7).plusMinutes(1)));
    }

    @Test
    void aZeroWindowMeansNoLimitAndUnpublishedResultsCannotBeContested() {
        assertTrue(ComplaintFlow.windowOpen(PUBLISHED, 0, PUBLISHED.plusYears(3)));
        assertFalse(ComplaintFlow.windowOpen(null, 7, PUBLISHED));
        assertFalse(ComplaintFlow.windowOpen(null, 0, PUBLISHED));
    }

    @Test
    void anOpenComplaintCanBeTakenAnsweredResolvedOrWithdrawn() {
        assertEquals("IN_REVIEW", ComplaintFlow.next("OPEN", "take"));
        assertEquals("OPEN", ComplaintFlow.next("OPEN", "comment"));
        assertEquals("ACCEPTED", ComplaintFlow.next("OPEN", "accept"));
        assertEquals("REJECTED", ComplaintFlow.next("IN_REVIEW", "reject"));
        assertEquals("WITHDRAWN", ComplaintFlow.next("IN_REVIEW", "withdraw"));
        assertEquals("IN_REVIEW", ComplaintFlow.next("IN_REVIEW", "comment"));
    }

    @Test
    void aComplaintInReviewCannotBeTakenAgain() {
        assertNull(ComplaintFlow.next("IN_REVIEW", "take"));
    }

    @Test
    void aClosedComplaintNeverChangesAgain() {
        for (String closed : new String[]{"ACCEPTED", "REJECTED", "WITHDRAWN"}) {
            assertFalse(ComplaintFlow.isActive(closed));
            for (String action : new String[]{"take", "comment", "accept", "reject", "withdraw"}) {
                assertNull(ComplaintFlow.next(closed, action));
            }
        }
    }

    @Test
    void anUnknownActionIsRefused() {
        assertNull(ComplaintFlow.next("OPEN", "delete"));
    }
}