package com.example.employeeplatform;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import org.springframework.boot.SpringApplication;

/**
 * Local development launcher: starts the real application against an embedded PostgreSQL
 * (no Docker or local database install needed) with the demo organisation seeded.
 *
 * <pre>./mvnw spring-boot:test-run</pre>
 *
 * Data is kept in {@code backend/target/dev-postgres} until {@code mvn clean}.
 */
public class TestEmployeePlatformApplication {

    public static void main(String[] args) {
        EmbeddedPostgres postgres;
        try {
            postgres = EmbeddedPostgres.builder()
                    .setDataDirectory(Path.of("target", "dev-postgres"))
                    .setCleanDataDirectory(false)
                    .setPort(54329)
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                postgres.close();
            } catch (IOException ignored) {
                // shutting down
            }
        }));

        System.setProperty("spring.datasource.url", postgres.getJdbcUrl("postgres", "postgres"));
        System.setProperty("spring.datasource.username", "postgres");
        System.setProperty("spring.datasource.password", "postgres");
        System.setProperty("spring.profiles.active", "demo");
        // Demo-friendly reminder timing; requests are still never auto-approved.
        System.setProperty("app.reminder.pending-after", "10m");
        System.setProperty("app.reminder.check-interval-ms", "60000");

        SpringApplication.from(EmployeePlatformApplication::main).run(args);
    }
}
