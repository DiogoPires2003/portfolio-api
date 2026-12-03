package io.github.diogopires2003.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-test-secret";
    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");

    private JwtService at(Instant instant, String secret) {
        return new JwtService(new AuthProperties(secret, "unused"), Clock.fixed(instant, ZoneOffset.UTC));
    }

    @Test
    void acceptsItsOwnTokensForThirtyDays() {
        String token = at(T0, SECRET).issue();
        assertThat(at(T0, SECRET).isValid(token)).isTrue();
        assertThat(at(T0.plus(Duration.ofDays(29)), SECRET).isValid(token)).isTrue();
        assertThat(at(T0.plus(Duration.ofDays(30)).plusSeconds(1), SECRET).isValid(token)).isFalse();
    }

    @Test
    void rejectsForgedOrMalformedTokens() {
        String foreign = at(T0, SECRET.replace('t', 'x')).issue();
        String token = at(T0, SECRET).issue();
        assertThat(at(T0, SECRET).isValid(foreign)).isFalse();
        assertThat(at(T0, SECRET).isValid(token.substring(0, token.length() - 2) + "AA")).isFalse();
        assertThat(at(T0, SECRET).isValid("not-a-jwt")).isFalse();
        assertThat(at(T0, SECRET).isValid("")).isFalse();
    }
}
