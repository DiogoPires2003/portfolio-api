package io.github.diogopires2003.api.common;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.diogopires2003.api.PostgresTestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(PostgresTestConfig.class)
@Testcontainers(disabledWithoutDocker = true)
class HealthIntegrationTest {

    @Autowired
    TestRestTemplate http;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void healthzAnswersOk() {
        assertThat(http.getForObject("/healthz", String.class)).isEqualTo("ok");
    }

    @Test
    void flywayCreatesBothSchemas() {
        var schemas = jdbc.queryForList(
                "SELECT schema_name FROM information_schema.schemata WHERE schema_name IN ('estudios','hexterra')",
                String.class);
        assertThat(schemas).containsExactlyInAnyOrder("estudios", "hexterra");
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() {
        var headers = new HttpHeaders();
        headers.setOrigin("https://diogopires2003.github.io");
        var ok = http.exchange("/healthz", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(ok.getHeaders().getAccessControlAllowOrigin()).isEqualTo("https://diogopires2003.github.io");

        headers.setOrigin("https://evil.example");
        var denied = http.exchange("/healthz", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(denied.getStatusCode().value()).isEqualTo(403);
    }
}
