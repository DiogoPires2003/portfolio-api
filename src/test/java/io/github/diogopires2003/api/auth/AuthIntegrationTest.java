package io.github.diogopires2003.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.diogopires2003.api.IntegrationTest;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

class AuthIntegrationTest extends IntegrationTest {

    @Autowired
    TestRestTemplate http;

    private ResponseEntity<Map> login(String password, String ip) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Forwarded-For", ip);
        return http.postForEntity("/api/auth/login", new HttpEntity<>(Map.of("password", password), headers), Map.class);
    }

    private int getAsignaturas(String authorization) {
        HttpHeaders headers = new HttpHeaders();
        if (authorization != null) {
            headers.set(HttpHeaders.AUTHORIZATION, authorization);
        }
        return http.exchange("/api/estudios/asignaturas", HttpMethod.GET, new HttpEntity<>(headers), String.class)
                .getStatusCode().value();
    }

    @Test
    void correctPasswordGivesAWorkingToken() {
        ResponseEntity<Map> res = login(PASSWORD, "10.0.0.1");
        String token = (String) res.getBody().get("token");
        assertThat(res.getStatusCode().value()).isEqualTo(200);
        assertThat(getAsignaturas("Bearer " + token)).isEqualTo(200);
    }

    @Test
    void wrongPasswordIsRejected() {
        assertThat(login("nope", "10.0.0.2").getStatusCode().value()).isEqualTo(401);
    }

    @Test
    void fiveFailuresFromOneIpLockItOut() {
        for (int i = 0; i < 5; i++) {
            assertThat(login("nope", "10.0.0.3").getStatusCode().value()).isEqualTo(401);
        }
        assertThat(login(PASSWORD, "10.0.0.3").getStatusCode().value()).isEqualTo(429);
        assertThat(login(PASSWORD, "10.0.0.4").getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void estudiosNeedsAValidToken() {
        assertThat(getAsignaturas(null)).isEqualTo(401);
        assertThat(getAsignaturas("Bearer not-a-jwt")).isEqualTo(401);
        assertThat(getAsignaturas("Basic abc")).isEqualTo(401);
    }
}
