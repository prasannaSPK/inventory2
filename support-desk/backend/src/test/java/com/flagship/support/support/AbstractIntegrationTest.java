package com.flagship.support.support;

import org.flywaydb.core.Flyway;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import com.flagship.support.security.JwtService;
import com.flagship.support.user.User;
import com.flagship.support.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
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
@AutoConfigureMockMvc
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK,
        properties = "spring.flyway.clean-disabled=false")
@Import(AbstractIntegrationTest.CleanMigrateConfig.class)
public abstract class AbstractIntegrationTest {

    private static final String EXTERNAL_URL = System.getenv("TEST_DB_URL");
    private static final PostgreSQLContainer<?> POSTGRES;

    static {
        if (EXTERNAL_URL == null || EXTERNAL_URL.isBlank()) {
            POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine").withDatabaseName("support");
            POSTGRES.start();
        } else {
            POSTGRES = null;
        }
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected JwtService jwtService;
    @Autowired
    protected UserRepository users;
    @Autowired
    protected JdbcTemplate jdbc;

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

    /** Mints a real RS256 access token for a seeded user. */
    protected String tokenFor(String email) {
        User u = users.findByEmailIgnoreCase(email).orElseThrow();
        return jwtService.createAccessToken(u);
    }

    protected static String bearer(String token) {
        return "Bearer " + token;
    }

    protected long ticketIdByTitlePrefix(String prefix) {
        return jdbc.queryForObject("select id from tickets where title like ? order by id limit 1", Long.class, prefix + "%");
    }

    protected long userId(String email) {
        return jdbc.queryForObject("select id from users where email = ?", Long.class, email);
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

