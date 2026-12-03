package io.github.diogopires2003.api.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class LoginRateLimiterTest {

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T10:00:00Z"));
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };

    @Test
    void blocksAfterFiveFailuresUntilTheWindowPasses() {
        LoginRateLimiter limiter = new LoginRateLimiter(clock);
        for (int i = 0; i < 4; i++) {
            limiter.recordFailure("1.1.1.1");
        }
        assertThat(limiter.isBlocked("1.1.1.1")).isFalse();
        limiter.recordFailure("1.1.1.1");
        assertThat(limiter.isBlocked("1.1.1.1")).isTrue();
        assertThat(limiter.isBlocked("2.2.2.2")).isFalse();

        now.set(now.get().plus(Duration.ofMinutes(15)));
        assertThat(limiter.isBlocked("1.1.1.1")).isFalse();
    }
}
