package io.github.diogopires2003.api.hexterra;

import jakarta.annotation.PreDestroy;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSnapshotStore implements SnapshotStore {

    private static final Logger log = LoggerFactory.getLogger(JdbcSnapshotStore.class);

    private final JdbcTemplate jdbc;
    private final ExecutorService writer = Executors.newSingleThreadExecutor(Thread.ofVirtual().factory());

    public JdbcSnapshotStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(String room, String tokenHash, String snapshot) {
        writer.execute(() -> {
            try {
                jdbc.update("""
                        INSERT INTO hexterra.room_snapshot (room, host_token_hash, snapshot, updated_at)
                        VALUES (?, ?, ?::jsonb, now())
                        ON CONFLICT (room) DO UPDATE
                        SET host_token_hash = EXCLUDED.host_token_hash,
                            snapshot = EXCLUDED.snapshot,
                            updated_at = EXCLUDED.updated_at
                        """, room, tokenHash, snapshot);
            } catch (RuntimeException e) {
                log.warn("No se pudo guardar el snapshot de la sala {}", room, e);
            }
        });
    }

    @Override
    public Optional<StoredRoom> find(String room) {
        return jdbc.query(
                "SELECT room, host_token_hash, snapshot::text FROM hexterra.room_snapshot WHERE room = ?",
                (rs, n) -> new StoredRoom(rs.getString(1), rs.getString(2), rs.getString(3)),
                room).stream().findFirst();
    }

    @Override
    public int deleteOlderThan(Instant cutoff) {
        return jdbc.update("DELETE FROM hexterra.room_snapshot WHERE updated_at < ?", Timestamp.from(cutoff));
    }

    @PreDestroy
    void shutdown() {
        writer.close();
    }
}
