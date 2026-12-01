package com.edunex.backend.service;

import com.edunex.backend.exception.ConflictException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Is a grade protected? True once the results of the class are under deliberation, approved or published. */
@Slf4j
@Component
public class ResultLockHolder {

    private static final String SQL = "select count(*) from student_results sr "
            + "join class_results cr on cr.id = sr.class_result_id "
            + "join baskets b on b.class_id = cr.class_id and b.semester = cr.semester "
            + "join basket_subjects bs on bs.basket_id = b.id "
            + "where sr.student_id = ? and bs.subject_id = ? and cr.status in ('PENDING_DELIBERATION', 'APPROVED', 'PUBLISHED')";

    private static volatile JdbcTemplate jdbc;

    public ResultLockHolder(JdbcTemplate template) {
        ResultLockHolder.jdbc = template;
    }

    public static void assertEditable(Long studentId, Long subjectId) {
        JdbcTemplate template = jdbc;
        if (template == null || studentId == null || subjectId == null) {
            return;
        }
        Integer count;
        try {
            count = template.queryForObject(SQL, Integer.class, studentId, subjectId);
        } catch (DataAccessException e) {
            log.error("Result protection could not be checked: {}", e.toString());
            return;
        }
        if (count != null && count > 0) {
            throw new ConflictException("The results of this class are under deliberation, approved or published: reopen them before changing a grade");
        }
    }

    public static boolean queryWorks() {
        try {
            jdbc.queryForObject(SQL, Integer.class, -1L, -1L);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }
}