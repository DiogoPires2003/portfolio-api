package io.github.diogopires2003.api.hexterra;

import java.time.Instant;
import java.util.Optional;

public interface SnapshotStore {

    void save(String room, String tokenHash, String snapshot);

    Optional<StoredRoom> find(String room);

    int deleteOlderThan(Instant cutoff);
}
