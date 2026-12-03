package com.edunex.backend.service;

import java.time.LocalDateTime;

/** The rules of a grade complaint, without any database: covered by unit tests. */
public final class ComplaintFlow {

    private ComplaintFlow() {
    }

    public static boolean isActive(String status) {
        return "OPEN".equals(status) || "IN_REVIEW".equals(status);
    }

    /** A complaint can be filed until windowDays after the publication (0 = no limit). */
    public static boolean windowOpen(LocalDateTime publishedAt, int windowDays, LocalDateTime now) {
        if (publishedAt == null) {
            return false;
        }
        if (windowDays <= 0) {
            return true;
        }
        return !now.isAfter(publishedAt.plusDays(windowDays));
    }

    /** The status after an action, or null when the action is not allowed from this status. */
    public static String next(String status, String action) {
        if (!isActive(status)) {
            return null;
        }
        return switch (action) {
            case "take" -> "OPEN".equals(status) ? "IN_REVIEW" : null;
            case "comment" -> status;
            case "accept" -> "ACCEPTED";
            case "reject" -> "REJECTED";
            case "withdraw" -> "WITHDRAWN";
            default -> null;
        };
    }
}