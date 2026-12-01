package com.edunex.backend.service;

import com.edunex.backend.exception.ConflictException;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class AnnualGuard {

    private static volatile JdbcTemplate jdbc;

    public AnnualGuard(JdbcTemplate template) {
        AnnualGuard.jdbc = template;
    }

    public static void assertNotLocked(Long classId) {
        JdbcTemplate template = jdbc;
        if (template == null || classId == null) {
            return;
        }
        Integer count;
        try {
            count = template.queryForObject("select count(*) from annual_result_sets where class_id = ? "
                    + "and status in ('PENDING_DELIBERATION', 'APPROVED', 'PUBLISHED')", Integer.class, classId);
        } catch (DataAccessException e) {
            return;
        }
        if (count != null && count > 0) {
            throw new ConflictException("The annual results of this class are under deliberation, approved or published: reopen them first");
        }
    }
}