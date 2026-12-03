package io.github.diogopires2003.api;

import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestConfig.class)
@Testcontainers(disabledWithoutDocker = true)
public abstract class IntegrationTest {

    public static final String PASSWORD = "secreto";
    public static final String JWT_SECRET = "test-secret-test-secret-test-secret-test-secret";

    private static final String HASH = new BCryptPasswordEncoder().encode(PASSWORD);

    @DynamicPropertySource
    static void authProperties(DynamicPropertyRegistry registry) {
        registry.add("app.auth.jwt-secret", () -> JWT_SECRET);
        registry.add("app.auth.password-hash", () -> HASH);
    }
}
