package com.flagship.orders.support;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/**
 * Boots the full application against a real PostgreSQL.
 * <ul>
 *   <li>Default: a Testcontainers {@code postgres:16-alpine} container (needs Docker).</li>
 *   <li>If {@code TEST_DB_URL} is set (e.g. CI service container or a local Postgres), that database
 *       is used instead. It is CLEANED and re-migrated at startup - point it at a throwaway DB.</li>
 * </ul>
 * The container is a JVM-wide singleton so all IT classes share one DB and one Spring context.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.clean-disabled=false")
@Import(AbstractIntegrationTest.CleanMigrateConfig.class)
public abstract class AbstractIntegrationTest {

    private static final String EXTERNAL_URL = System.getenv("TEST_DB_URL");
    private static final PostgreSQLContainer<?> POSTGRES;

    static {
        if (EXTERNAL_URL == null || EXTERNAL_URL.isBlank()) {
            POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("orders");
            POSTGRES.start();
        } else {
            POSTGRES = null;
        }
    }

    @LocalServerPort
    protected int port;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        if (POSTGRES != null) {
            registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
            registry.add("spring.datasource.username", POSTGRES::getUsername);
            registry.add("spring.datasource.password", POSTGRES::getPassword);
        } else {
            registry.add("spring.datasource.url", () -> EXTERNAL_URL);
            registry.add("spring.datasource.username", () -> env("TEST_DB_USERNAME", "postgres"));
            registry.add("spring.datasource.password", () -> env("TEST_DB_PASSWORD", "postgres"));
        }
    }

    protected TestApi api() {
        return new TestApi("http://localhost:" + port);
    }

    private static String env(String key, String def) {
        String v = System.getenv(key);
        return v == null ? def : v;
    }

    @TestConfiguration
    static class CleanMigrateConfig {
        @Bean
        FlywayMigrationStrategy cleanMigrate() {
            return (Flyway flyway) -> {
                flyway.clean();
                flyway.migrate();
            };
        }
    }
}
