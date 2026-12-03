package io.github.diogopires2003.api.hexterra;

import java.time.Clock;
import java.time.Duration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SnapshotCleanup {

    static final Duration MAX_AGE = Duration.ofDays(7);

    private final SnapshotStore store;
    private final Clock clock;

    public SnapshotCleanup(SnapshotStore store, Clock clock) {
        this.store = store;
        this.clock = clock;
    }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT6H")
    public void purge() {
        store.deleteOlderThan(clock.instant().minus(MAX_AGE));
    }
}
