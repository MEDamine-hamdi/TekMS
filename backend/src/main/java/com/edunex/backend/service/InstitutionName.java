package com.edunex.backend.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** The name printed at the top of the documents: the institution of the current user. */
@Component
@RequiredArgsConstructor
public class InstitutionName {

    private final JdbcTemplate jdbc;

    @Value("${app.institution-name:Tek-MS}")
    private String fallback;

    public String get() {
        Long id = com.edunex.backend.tenant.TenantContext.get();
        if (id != null && id > 0) {
            try {
                String table = jdbc.queryForObject("select table_name from information_schema.tables where table_schema = current_schema() "
                        + "and table_name in ('universities', 'university') order by table_name desc limit 1", String.class);
                String name = jdbc.queryForObject("select name from " + table + " where id = ?", String.class, id);
                if (name != null && !name.isBlank()) {
                    return name.trim();
                }
            } catch (RuntimeException ignored) {
                // the fallback below is used
            }
        }
        return fallback;
    }
}