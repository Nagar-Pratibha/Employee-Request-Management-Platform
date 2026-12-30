package com.example.employeeplatform;

import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import org.springframework.boot.SpringApplication;

/**
 * Local development launcher: starts the real application against an embedded PostgreSQL
 * (no Docker or local database install needed) with the demo organisation seeded.
 *
 * <pre>DEMO_PASSWORD=&lt;choose-one&gt; ./mvnw spring-boot:test-run</pre>
 *
 * Data is kept in {@code backend/target/dev-postgres} until {@code mvn clean}.
 */
public class TestEmployeePlatformApplication {

    public static void main(String[] args) {
        String demoPassword = System.getenv("DEMO_PASSWORD");
        if (demoPassword == null || demoPassword.length() < 8) {
            System.err.println("Set DEMO_PASSWORD (at least 8 characters) to the password the demo accounts "
                    + "should use, e.g. in PowerShell: $env:DEMO_PASSWORD=\"<choose-one>\"");
            System.exit(1);
        }
        Path dataDir = Path.of("target", "dev-postgres");
        // DEMO_RESET=true wipes the local database so the demo data is seeded again from scratch.
        if ("true".equalsIgnoreCase(System.getenv("DEMO_RESET"))) {
            deleteRecursively(dataDir);
            System.out.println("DEMO_RESET=true: local demo database deleted, demo data will be re-seeded.");
        }
        EmbeddedPostgres postgres;
        try {
            postgres = EmbeddedPostgres.builder()
                    .setDataDirectory(dataDir)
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

    private static void deleteRecursively(Path dir) {
        if (!Files.exists(dir)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(dir)) {
            paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.delete(p);
                } catch (IOException e) {
                    throw new UncheckedIOException("Cannot delete " + p
                            + " - is another instance (or postgres.exe) still running?", e);
                }
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
