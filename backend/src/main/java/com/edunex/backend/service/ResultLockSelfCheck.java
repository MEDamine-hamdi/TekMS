package com.edunex.backend.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

/** Runs only in the safety step (APP_TENANCY_SELFCHECK=true): the protection query must work. */
@Component
public class ResultLockSelfCheck implements CommandLineRunner {

    @Value("${app.tenancy.selfcheck:false}")
    private boolean enabled;

    @Override
    public void run(String... args) {
        if (enabled && !ResultLockHolder.queryWorks()) {
            throw new IllegalStateException("RESULT PROTECTION SELF-CHECK FAILED: the protection query does not run on this database");
        }
    }
}