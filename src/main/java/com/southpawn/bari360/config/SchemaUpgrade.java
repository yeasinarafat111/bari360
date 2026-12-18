package com.southpawn.bari360.config;

import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate (ddl-auto: update) puts a CHECK constraint on enum columns when it creates a table and never changes it.
 * Roles (ADMIN, INSPECTOR), job statuses (QUOTED ... CLOSED), technician verification statuses and evidence kinds
 * (DISPUTE, INSPECTION) are new values, so on an existing PostgreSQL database the old constraints would reject them.
 * Drop them once (a missing table or constraint is fine); the enums still validate in Java.
 */
@Component
@Order(0)
public class SchemaUpgrade implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrade.class);

    private final DataSource dataSource;

    public SchemaUpgrade(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public void run(ApplicationArguments args) {
        try (var c = dataSource.getConnection()) {
            if (!"PostgreSQL".equalsIgnoreCase(c.getMetaData().getDatabaseProductName())) return;
        } catch (Exception e) {
            log.warn("schema upgrade skipped: {}", e.getClass().getSimpleName());
            return;
        }
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        for (String sql : new String[]{
                "ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check",
                "ALTER TABLE jobs DROP CONSTRAINT IF EXISTS jobs_status_check",
                "ALTER TABLE technicians DROP CONSTRAINT IF EXISTS technicians_verification_status_check",
                "ALTER TABLE evidence_files DROP CONSTRAINT IF EXISTS evidence_files_kind_check"}) {
            try {
                jdbc.execute(sql);
            } catch (RuntimeException e) {
                log.warn("schema upgrade step failed: {}", e.getClass().getSimpleName());
            }
        }
    }
}
