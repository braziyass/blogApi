package com.emsi.blog.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate's ddl-auto=update never changes a column's type, so tables created
 * earlier keep content as varchar(255). Widen them to TEXT (safe to repeat).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaUpgrade implements ApplicationRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        for (String table : new String[] {"blogs", "comments"}) {
            try {
                jdbcTemplate.execute("ALTER TABLE " + table + " ALTER COLUMN content TYPE TEXT");
            } catch (Exception e) {
                log.warn("Could not widen {}.content: {}", table, e.getMessage());
            }
        }
    }
}
