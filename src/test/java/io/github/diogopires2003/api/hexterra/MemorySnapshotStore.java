package io.github.diogopires2003.api.hexterra;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

class MemorySnapshotStore implements SnapshotStore {

    final Map<String, StoredRoom> rows = new HashMap<>();

    @Override
    public void save(String room, String tokenHash, String snapshot) {
        rows.put(room, new StoredRoom(room, tokenHash, snapshot));
    }

    @Override
    public Optional<StoredRoom> find(String room) {
        return Optional.ofNullable(rows.get(room));
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        return 0;
    }
}
