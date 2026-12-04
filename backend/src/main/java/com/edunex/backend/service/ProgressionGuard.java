package com.edunex.backend.service;

import com.edunex.backend.exception.ConflictException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** The annual results cannot be reopened while the progression built on them is in deliberation, approved or published. */
@Component
public class ProgressionGuard {

    private static volatile JdbcTemplate jdbc;

    public ProgressionGuard(JdbcTemplate template) {
        ProgressionGuard.jdbc = template;
    }

    public static void assertNotLocked(Long classId) {
        JdbcTemplate template = jdbc;
        if (template == null || classId == null) {
            return;
        }
        Integer count;
        try {
            count = template.queryForObject("select count(*) from progression_sets where class_id = ? "
                    + "and status in ('PENDING_DELIBERATION', 'APPROVED', 'PUBLISHED')", Integer.class, classId);
        } catch (DataAccessException e) {
            return;
        }
        if (count != null && count > 0) {
            throw new ConflictException("The progression of this class is under deliberation, approved or published: reopen it first");
        }
    }
}